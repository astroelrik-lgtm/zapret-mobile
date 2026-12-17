package local.zapret.mobile;

import java.net.IDN;
import java.util.*;

/** Configuration is data only. No shell, file paths, bind options or external scripts. */
final class Rules {
    static final String DEFAULT="# Название = параметры ByeDPI\n# Мой профиль = -s 1+s -s 5+s\n"
        +"# Импульс 2 = --lua-desync=multisplit:pos=1,midsld\n";
    static final String SITES="# Домен, домен = профиль или !исключение\n# example.org\n"
        +"# video.example.org = Мой профиль\n# !static.example.org\n";
    final List<Profiles> profiles=new ArrayList<>(Arrays.asList(Profiles.ALL));
    final Map<String,Integer> hosts=new LinkedHashMap<>();
    final List<String> checks=new ArrayList<>();
    final String text,sites;
    final int activeCount;
    Rules(String text,String sites){
        this.text=clean(text);this.sites=clean(sites);
        parse(this.text,false);activeCount=profiles.size();parse(this.sites,true);
    }
    private static String clean(String s){
        if(s==null || s.length()>32768 || s.indexOf('\0')>=0)throw new IllegalArgumentException("Лимит поля — 32 768 символов");
        return s.replace("\uFEFF","").replace("\r\n","\n").replace('\r','\n');
    }
    private void parse(String s,boolean site){
        int n=0;
        for(String row:s.split("\n")){
            n++;
            String v=row.trim();
            if(v.isEmpty()||v.startsWith("#")||v.startsWith(";"))continue;
            try{
                if(site)site(v);else strategy(v);
            }catch(IllegalArgumentException e){
                throw new IllegalArgumentException((site?"Сайты":"Стратегии")+", строка "+n+". "+e.getMessage());
            }
        }
    }
    int find(String alias){
        if(alias.equalsIgnoreCase("direct"))return Profiles.DIRECT;
        if(alias.equalsIgnoreCase("auto"))return 0;
        for(int i=0;i<profiles.size();i++){
            String name=profiles.get(i).name;
            if(alias.equalsIgnoreCase(name)||alias.equalsIgnoreCase(name.split(" · ")[0])
                    ||(name.contains(" · ")&&alias.equalsIgnoreCase(name.split(" · ")[1])))return i;
        }
        return -1;
    }
    private void strategy(String line){
        if(profiles.size()>=Profiles.ALL.length+12)throw new IllegalArgumentException("Можно добавить до 12 стратегий");
        int eq=line.indexOf('=');
        boolean raw=line.startsWith("-");
        if(!raw&&eq<1)throw new IllegalArgumentException("Нужно название и знак =");
        String name=raw?"Своя "+(profiles.size()-Profiles.ALL.length+1):line.substring(0,eq).trim();
        if(!name.matches("[\\p{L}\\p{N} _.-]{1,36}")||find(name)>=0)
            throw new IllegalArgumentException("Нужно уникальное название длиной до 36 символов");
        String flags=(raw?line:line.substring(eq+1).trim()).replaceAll("\\s+"," ");
        if(flags.startsWith("--lua-desync="))flags=translate(flags);
        String[] parts=flags.split(" ");
        if(parts.length<2||parts.length>24||parts.length%2!=0)throw new IllegalArgumentException("Нужны пары параметр и значение");
        boolean action=false,fake=false,ttl=false,record=false,relative=false;
        for(int i=0;i<parts.length;i+=2){
            String key=parts[i],arg=parts[i+1];
            if(key.equals("-t")){
                if(ttl||!arg.matches("[1-9]|1[0-6]"))throw new IllegalArgumentException("TTL от 1 до 16");
                ttl=true;
            }else{
                if(!key.matches("-[sdfr]")||!arg.matches("-?(0|[1-9][0-9]{0,2})(\\+[slmx])?"))
                    throw new IllegalArgumentException("Разрешены только -s, -d, -f, -r, -t и позиции внутри имени");
                if(key.equals("-r")){
                    if(!arg.matches("[1-9][0-9]{0,1}(\\+s)?"))throw new IllegalArgumentException("Для -r укажите 1–99 или 1+s");
                    record=true;
                }
                if(arg.matches(".*\\+[lmx]"))relative=true;
                if(key.equals("-f"))fake=true;
                action=true;
            }
        }
        if(!action||fake!=ttl||record&&relative)throw new IllegalArgumentException("Для -f нужен -t. Позиции l, m, x несовместимы с -r");
        for(Profiles p:profiles)if(p.flags.equals("-K t "+flags+" -A n"))throw new IllegalArgumentException("Уже есть «"+p.name+"»");
        profiles.add(new Profiles(name,"Своя стратегия • "+flags,"-K t "+flags+" -A n"));
    }
    private static String translate(String input){
        String[] cfg=input.split(":pos=",-1);
        if(cfg.length!=2||!cfg[0].matches("--lua-desync=multi(split|disorder)"))
            throw new IllegalArgumentException("Поддерживаются отдельные строки multisplit и multidisorder с pos=");
        String key=cfg[0].endsWith("split")?"-s ":"-d ";
        List<String> tokens=new ArrayList<>();
        for(String p:cfg[1].split(",",-1)){
            String pos=p;
            String[] markers={"host","sld","midsld","endhost"};
            for(int i=0;i<markers.length;i++)if(p.startsWith(markers[i])){
                String delta=p.substring(markers[i].length());
                if(!delta.matches("([+-][1-9][0-9]{0,2})?"))throw new IllegalArgumentException("Некорректная позиция");
                pos=(delta.isEmpty()?"0":delta.replace("+",""))+"+"+"slmx".charAt(i);
            }
            tokens.add(key+pos);
        }
        return String.join(" ",tokens);
    }
    private void site(String v){
        int eq=v.indexOf('=');
        String host=eq<0?v:v.substring(0,eq).trim();
        boolean skip=host.startsWith("!");
        if(skip&&eq>=0)throw new IllegalArgumentException("Исключению не нужен профиль");
        if(skip)host=host.substring(1);
        if(host.startsWith("*."))host=host.substring(2);
        host=IDN.toASCII(host,IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
        if(host.length()>253||!host.matches("([a-z0-9-]{1,63}\\.)+[a-z][a-z0-9-]{1,62}")||
                host.matches(".*\\.(local|internal|localhost|lan|home|invalid|test|arpa|onion)"))
            throw new IllegalArgumentException("Нужен домен без протокола, пути или порта");
        int id=skip?Profiles.DIRECT:(eq<0?0:find(v.substring(eq+1).trim()));
        if(id<0){
            String alias=v.substring(eq+1).trim();
            for(Profiles item:Profiles.LEGACY){
                String[] parts=item.name.split(" · ");
                if(item.name.equalsIgnoreCase(alias)||parts[0].equalsIgnoreCase(alias)||
                        parts.length>1&&parts[1].equalsIgnoreCase(alias)){
                    id=profiles.size();profiles.add(item);break;
                }
            }
        }
        if(id<0)throw new IllegalArgumentException("Профиль не найден");
        if(hosts.size()>=512||hosts.containsKey(host))throw new IllegalArgumentException("Повтор домена или больше 512 строк");
        hosts.put(host,id);
        if(id==0&&checks.size()<4)checks.add(host);
    }
    int rule(String host){
        while(true){
            Integer n=hosts.get(host);
            if(n!=null)return n;
            int dot=host.indexOf('.');
            if(dot<0)return -1;
            host=host.substring(dot+1);
        }
    }
    String[] names(){
        String[] a=new String[profiles.size()];
        for(int i=0;i<a.length;i++)a[i]=profiles.get(i).name;
        return a;
    }
    String encode(){ return "[strategies]\n"+text+"\n[sites]\n"+sites; }
    static Rules decode(String data){
        data=data.replace("\uFEFF","").replace("\r\n","\n");
        int mark=data.indexOf("\n[sites]\n");
        if(!data.startsWith("[strategies]\n")||mark<13)throw new IllegalArgumentException("Ожидаются разделы [strategies] и [sites]");
        return new Rules(data.substring(13,mark),data.substring(mark+9));
    }
}

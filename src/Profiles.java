package local.zapret.mobile;

import java.util.*;

final class Profiles {
    private static final String UDP = "-K u -V 53 -A n -K u -V 443 -A n -K u -a 4 -t 5 -A n ";
    private static final String VIDEO = "-H :googlevideo.com -d 13+s -s 16+s -d 21+s -s 24+s -d 30+s -s 33+s -A n ";
    private static final String TCP = "-d 2+s -s 5+s";
    private static final String BASE = UDP + VIDEO;
    // Voice traffic, other UDP, the video CDN, then general TLS. Retry only
    // the handshake on TLS errors/resets. Never replay arbitrary application data.
    private static final String AUTO = "-K u -V 50000-65535 -a 4 -t 5 -A n -K u -A n "
        + VIDEO + "-K t " + TCP + " -A t,s -d 1+s -d 4+s -s 8+s -A n -V 443 -s 1 -A n";
    final String name, description, flags;
    Profiles(String name, String description, String flags) {
        this.name = name;
        this.description = description;
        this.flags = flags;
    }
    private static Profiles pc(String code,String title,String flags) {
        return new Profiles(title+" · "+code, "Вариант для Android по мотивам general "
            +code+". Для TLS используются параметры "+flags, "-K t "+flags+" -A n");
    }
    // Original IDs remain available only for importing named site rules and regression tests.
    static final Profiles[] LEGACY = {
        new Profiles("Авто", "Проверяет доступность сервисов и выбирает стратегию для каждого отдельно.", AUTO),
        new Profiles("Резервный", "Другие точки разделения TCP, без обработки UDP.", "-H :googlevideo.com -d 13+s -s 16+s -d 30+s -s 33+s -A n -d 1+s -d 4+s -s 8+s"),
        new Profiles("Разделение TCP", "Две точки разделения для всех адресов. UDP без изменений.", TCP),
        new Profiles("Домены из архива", "Правило TCP только для 40 доменов Discord и YouTube.", "-H @hosts -d 1 -A n"),
        new Profiles("Видео и TCP", "Те же правила, что в «Авто», без обработки UDP.", VIDEO + TCP),
        new Profiles("Голос • 2 пакета", "Уменьшает число дополнительных пакетов UDP с четырёх до двух.", BASE.replace("-a 4","-a 2") + TCP),
        new Profiles("Голос • TTL 3", "Для коротких маршрутов. Снижает TTL дополнительных пакетов UDP.", BASE.replace("-t 5","-t 3") + TCP),
        new Profiles("Голос • TTL 7", "Увеличивает TTL дополнительных пакетов UDP до семи.", BASE.replace("-t 5","-t 7") + TCP),
        new Profiles("Голос • узкий диапазон", "Обрабатывает UDP только на портах 50000–65535.", "-K u -V 50000-65535 -a 4 -t 5 -A n " + VIDEO + TCP),
        new Profiles("TLS • начало", "Разделяет запись TLS в начале имени сервера.", BASE + "-r 1+s"),
        new Profiles("TLS • два фрагмента", "Разделяет запись TLS и меняет порядок отправки частей TCP.", BASE + "-r 3+s -d 1"),
        new Profiles("TCP • три части", "Делит начальные данные без изменения порядка.", BASE + "-s 1+s -s 4+s"),
        new Profiles("TCP • смена порядка", "Меняет порядок двух частей без дополнительного деления.", BASE + "-d 1+s"),
        new Profiles("TCP • расширенный", "Три точки разделения для остальных адресов с сохранением правил видео и голоса.", BASE + "-d 1+s -d 4+s -s 8+s"),
        new Profiles("Напрямую","Передаёт пакеты через туннель без изменений.","-K t -A n"),
        new Profiles("Северное сияние","Два разделения внутри имени сервера, как MultiSplit на ТВ.","-K t -s 1+s -s 4+s -A n"),
        pc("General","Старт","-s 1"),
        pc("ALT","Фантом","-f 1 -t 5 -s 2+s"),
        pc("ALT2","Квант","-s 2"),
        pc("ALT3","Мираж","-f 1+s -t 5 -s 0+m"),
        pc("ALT4","Пульсар","-f 1 -t 4 -s 1+s -s 4+s"),
        pc("ALT5","Комета","-d 1 -d 0+m"),
        pc("ALT6","Импульс","-s 1 -s 0+m"),
        pc("ALT7","Призма","-s 2 -s 2+l -s 2+m -s -3+x"),
        pc("ALT8","Призрак","-f 1 -t 4"),
        pc("ALT9","Спектр","-f 0+l -t 4 -s 0+m -s 0+x"),
        pc("ALT10","Дымка","-f 1 -t 3"),
        pc("ALT11","Каскад","-f 1 -t 3 -s 1+s"),
        pc("ALT12","Вспышка","-f 1 -t 5 -s 1+s"),
        pc("ALT13","Горизонт","-f 1+s -t 4 -s -1+x"),
        pc("ALT14","Вихрь","-f 1 -t 5 -d 0+m"),
        pc("EXP","Орбита","-s 1 -f 1+s -t 4"),
        pc("FAKE TLS AUTO","Полюс","-f 1 -t 4 -d 0+m"),
        pc("FAKE TLS AUTO ALT","Грань","-f 1 -t 5 -s 2+l -s -1+m"),
        pc("FAKE TLS AUTO ALT2","Лазурь","-f 1 -t 5 -s 5+s"),
        pc("FAKE TLS AUTO ALT3","Орион","-f 1 -t 4 -s -1+m -s -1+x"),
        pc("FAKE TLS AUTO ALT4","Шторм","-f 1 -t 3 -d 0+m"),
        pc("SIMPLE FAKE","Искра","-f 1+s -t 5"),
        pc("SIMPLE FAKE ALT","Иней","-f 1+s -t 3"),
        pc("SIMPLE FAKE ALT2","Эхо","-f 1+s -t 7"),
        new Profiles("Стриж","Одно разделение в имени без ожидания отправки.","-K t -J -s 1+s -A n"),
        new Profiles("Бриз","Одно разделение в середине домена без ожидания.","-K t -J -s 0+m -A n"),
        new Profiles("Рывок","Разделение после двух байтов без ожидания.","-K t -J -s 2 -A n"),
        new Profiles("Луч","Одна запись TLS делится в начале без задержки TCP.","-K t -r 1 -A n")
    };
    static final Profiles[] ALL={LEGACY[0],LEGACY[13],LEGACY[4],LEGACY[1],LEGACY[14]};
    static final int DIRECT=ALL.length-1;
    static int fromOldMode(int id){
        if(id>=0&&id<LEGACY.length)
            for(int i=0;i<ALL.length;i++)if(ALL[i]==LEGACY[id])return i;
        return 0;
    }
    static int valid(int index) { return index >= 0 && index < ALL.length ? index : 0; }
    static String[] bundle(List<Profiles> list,int selected,int port,String hosts) {
        List<String> a=new ArrayList<>(Arrays.asList("ciadpi","-i","127.0.0.1","-p",Integer.toString(port)));
        for(int i=0;i<list.size();i++){
            if(i!=0)Collections.addAll(a,"-A","n");
            Collections.addAll(a,"-Z",Integer.toString(i));
            for(String token:list.get(i==0?selected:i).flags.split(" "))
                a.add(token.equals("@hosts")?hosts:token);
        }
        return a.toArray(new String[0]);
    }
    static String[] names() {
        String[] result = new String[ALL.length];
        for (int i=0; i<result.length; i++) result[i]=ALL[i].name;
        return result;
    }
    String[] arguments(int port, String hosts) {
        List<String> args = new ArrayList<>(Arrays.asList("ciadpi","-i","127.0.0.1","-p",Integer.toString(port)));
        for (String token : flags.split(" ")) args.add(token.equals("@hosts") ? hosts : token);
        return args.toArray(new String[0]);
    }
}

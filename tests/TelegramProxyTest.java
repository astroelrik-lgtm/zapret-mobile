package local.zapret.mobile;

public class TelegramProxyTest {
    private static void expect(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] args){
        String key="0123456789abcdef0123456789abcdef";
        String link="https://t.me/proxy?server=mt7.telehelp.one&port=443&secret="+key;
        String other=link.replace("mt7","mt3").replace(key,"ee"+key+"616263");
        expect(TelegramProxy.read(link+"\n"+other+" "+link).size()==2);
        expect(TelegramProxy.parse(link).link().equals(link.replace("https://t.me/","tg://")));
        expect(TelegramProxy.read(TelegramProxy.encode(TelegramProxy.read(other))).get(0).secret.equals("ee"+key+"616263"));
        expect(TelegramProxy.published("<a href=\""+link.replace("&","&amp;")+"\">",false).size()==1);
        expect(TelegramProxy.published(link,true).isEmpty());
        expect(TelegramProxy.published(link.replace("mt7.telehelp.one","eviltelehelp.one"),false).isEmpty());
        expect(TelegramProxy.read("").isEmpty());
        for(String bad:new String[]{"127.0.0.1","169.254.169.254","10.0.0.1","999.1.1.1","a..com","user@a.com","localhost","[::1]","a.local"}){
            reject(link.replace("mt7.telehelp.one",bad));
        }
        reject(link+"&port=22");reject(link.replace("443","65536"));reject(link.replace(key,"INVALID"));
        reject(link.replace("t.me","example.org"));reject(link.replace("443","0"));
        System.out.println("MTProxy tests OK");
    }
    static void reject(String text){
        try{TelegramProxy.parse(text);throw new AssertionError();}
        catch(IllegalArgumentException expected){}
    }
}

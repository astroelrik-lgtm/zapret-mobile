package local.zapret.mobile;

import java.util.*;

public final class RulesTest {
    static void expect(boolean b){if(!b)throw new AssertionError();}
    static void reject(String profiles,String sites){
        try{new Rules(profiles,sites);throw new AssertionError(profiles+" "+sites);}
        catch(IllegalArgumentException expected){}
    }
    public static void main(String[] args){
        Rules r=new Rules("Луна = -s 3+s -d 6+s\nЛиния = --lua-desync=multisplit:pos=3,midsld,endhost-2",
            "WWW.Example.org = Луна\n!img.www.example.org\nexample.org\nпример.рф = ALT7");
        expect(r.rule("cdn.www.example.org")==44);
        expect(r.rule("img.www.example.org")==Profiles.DIRECT);
        expect(r.rule("other.example.org")==0&&r.rule("notexample.org")==-1);
        expect(r.rule("xn--e1afmkfd.xn--p1ai")==r.find("Призма"));
        expect(r.profiles.get(45).flags.contains("-s 3 -s 0+m -s -2+x"));
        expect(Rules.decode(r.encode()).encode().equals(r.encode()));
        expect(Rules.decode(new Rules("","").encode()).sites.isEmpty());
        expect(new Rules(Rules.DEFAULT,Rules.SITES).profiles.size()==44);
        expect(Profiles.bundle(r.profiles,0,54321,"hosts").length<4096);
        for(String bad:new String[]{"-i 0.0.0.0","-p 8888","-H secret.txt","-s 3 & dir","start winws2.exe",
            "-s 1 -A n","-t 0","-t 1","-r 3 -s 1+m","-f 1","-s 1+s;","-s 0xaaaa","-Z 1",
            "--lua-desync=unknown:pos=3","-s 1\n-s 1","A = -d 1\nA = -d 2"})reject(bad,"");
        for(String bad:new String[]{"127.0.0.1","example.org = bad","localhost","a.local","sample.org:443",
            "https://example.org","x.org\nX.ORG","!example.org = Авто","test.org/path","user@a.com"})reject("",bad);
        System.out.println("Rules OK, built-ins "+Profiles.ALL.length);
    }
}

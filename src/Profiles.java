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
    private Profiles(String name, String description, String flags) {
        this.name = name;
        this.description = description;
        this.flags = flags;
    }
    static final Profiles[] ALL = {
        new Profiles("Авто", "Учитывает адрес и протокол. При некоторых ошибках TLS пробует другой способ подключения.", AUTO),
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
        new Profiles("TCP • расширенный", "Три точки разделения для остальных адресов с сохранением правил видео и голоса.", BASE + "-d 1+s -d 4+s -s 8+s")
    };
    static int valid(int index) { return index >= 0 && index < ALL.length ? index : 0; }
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

import java.lang.reflect.Method;
import java.util.Locale;
import org.bukkit.event.EventPriority;
import org.originmc.fbasics.util.SettingsUtils;

public class Locales {
    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        int failed=0;
        if (SettingsUtils.getEventPriority("high") != EventPriority.HIGH) {
            failed++; System.out.println("FAIL Turkish priority");
        }
        for (String adapter : new String[]{"mineage","v2_7"}) {
            Class<?> type = Class.forName("org.originmc.fbasics.factions." + adapter + ".FactionsHook");
            Method parse = type.getDeclaredMethod("parseRel",String.class);
            parse.setAccessible(true);
            for (String role : new String[]{"Officer","Recruit","admin","moderator","normal"}) {
                Object relation = parse.invoke(type.newInstance(),role);
                if (relation == null) {failed++; System.out.println("FAIL " + adapter + " " + role);}
            }
        }
        if (failed!=0) throw new AssertionError("Locale failures "+failed);
        System.out.println("PASS locale-neutral priority and relations for Mineage and 2.7 adapters");
    }
}

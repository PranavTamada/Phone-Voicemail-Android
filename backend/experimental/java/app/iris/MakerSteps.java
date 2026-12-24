package app.iris;

import java.util.Locale;

/** Where each maker hides the switches that keep an app alive. The words change between versions of their systems. */
final class MakerSteps {
    final String maker,build,background;
    /** Followed on a real phone of this maker. Until then the screen says so. */
    final boolean confirmed;
    private MakerSteps(String maker,String build,String background,boolean confirmed){
        this.maker=maker;this.build=build;this.background=background;this.confirmed=confirmed;
    }
    static MakerSteps of(String manufacturer,String brand){
        String who=((manufacturer==null?"":manufacturer)+" "+(brand==null?"":brand)).toLowerCase(Locale.ROOT);
        if(who.contains("realme") || who.contains("oppo") || who.contains("oneplus")){
            String name=who.contains("realme")?"realme":who.contains("oneplus")?"OnePlus":"Oppo";
            return new MakerSteps(name,"About device → Version → Build number",
                "In App info open Battery usage. Turn on Allow background activity and Allow auto launch.",false);
        }
        if(who.contains("xiaomi") || who.contains("redmi") || who.contains("poco"))
            return new MakerSteps("Xiaomi","About phone → OS version",
                "In App info turn on Autostart. Then open Battery saver and choose No restrictions. "+
                "If starting voicemail is refused, also turn on USB debugging (Security settings) in Developer options.",false);
        if(who.contains("vivo") || who.contains("iqoo"))
            return new MakerSteps("Vivo","About phone → Software version",
                "In Settings open Battery → Background power consumption management → Iris Device and choose Don't restrict. "+
                "In App info → Permissions turn on Autostart.",false);
        if(who.contains("samsung"))
            return new MakerSteps("Samsung","About phone → Software information → Build number",
                "In Settings open Battery → Background usage limits → Never sleeping apps and add Iris Device.",false);
        return new MakerSteps("","About phone → Build number",
            "In App info open Battery and choose Unrestricted.",false);
    }
    String note(){return confirmed?"":maker.isEmpty()?"The names may differ on your phone.":
        "These steps for "+maker+" are not confirmed on a real phone yet. The names may differ.";}
}

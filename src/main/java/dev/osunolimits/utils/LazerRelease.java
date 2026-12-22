package dev.osunolimits.utils;

import dev.osunolimits.main.App;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.utils.osu.OsuConverter;
import dev.osunolimits.utils.osu.PermissionHelper;

/**
 * Pages about TSG lazer stay hidden until LAZER_PUBLIC=true is set in .config/.env.
 * Before that only developers see them, for everybody else they do not exist.
 */
public final class LazerRelease {

    private LazerRelease() {}

    public static boolean isPublic() {
        return "true".equalsIgnoreCase(App.env.get("LAZER_PUBLIC"));
    }

    /** TSG!cheat: plays with the cheats of TSG lazer, cheat (12) and cheat + relax (16). */
    public static boolean isCheatMode(String mode) {
        return "12".equals(mode) || "16".equals(mode);
    }

    public static boolean isCheatMode(int mode) {
        return mode == 12 || mode == 16;
    }

    /** The mode from the address, or null when there is no such mode (or not for this visitor). */
    public static Integer mode(ShiinaRequest shiina, String mode) {
        boolean valid = isCheatMode(mode) ? visible(shiina) : OsuConverter.checkForValidMode(mode);
        return valid ? Integer.valueOf(mode) : null;
    }

    public static boolean visible(ShiinaRequest shiina) {
        return isPublic() || (shiina.loggedIn
                && PermissionHelper.hasPrivileges(shiina.user.priv, PermissionHelper.Privileges.DEVELOPER));
    }
}

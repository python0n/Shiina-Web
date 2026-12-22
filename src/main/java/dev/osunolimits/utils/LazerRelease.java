package dev.osunolimits.utils;

import dev.osunolimits.main.App;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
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

    public static boolean visible(ShiinaRequest shiina) {
        return isPublic() || (shiina.loggedIn
                && PermissionHelper.hasPrivileges(shiina.user.priv, PermissionHelper.Privileges.DEVELOPER));
    }
}

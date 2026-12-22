package dev.osunolimits.routes.ap.post;

import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.utils.osu.PermissionHelper;
import spark.Request;
import spark.Response;

/** Closes or opens again an error of the lazer client or a report of a player. */
public class HandleLazerFeedback extends Shiina {

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        if (!shiina.loggedIn
                || !PermissionHelper.hasPrivileges(shiina.user.priv, PermissionHelper.Privileges.MODERATOR)) {
            res.status(403);
            return redirect(res, shiina, "/");
        }

        String back = req.queryParamOrDefault("back", "");
        // only our own lists, so the redirect cannot leave the panel
        if (!back.matches("tab=(errors|reports)&state=(open|fixed|ignored|reviewed|all)(&page=\\d{1,6})?")) {
            back = "tab=errors&state=open";
        }
        String id = req.queryParamOrDefault("id", "");
        String action = req.queryParamOrDefault("action", "");
        String note = req.queryParamOrDefault("note", "").trim();
        if (note.length() > 255) note = note.substring(0, 255);

        if (id.matches("\\d{1,9}")) {
            if (back.startsWith("tab=errors") && action.matches("open|fixed|ignored")) {
                shiina.mysql.Exec("UPDATE lazer_errors SET state = ?, reviewed_by = ?, "
                        + "note = IF(? = '', note, ?) WHERE id = ?", action, shiina.user.id, note, note, Integer.parseInt(id));
            } else if (back.startsWith("tab=reports") && "reviewed".equals(action)) {
                shiina.mysql.Exec("UPDATE lazer_reports SET reviewed_at = NOW(), reviewed_by = ?, note = ? "
                        + "WHERE id = ? AND reviewed_at IS NULL", shiina.user.id, note, Integer.parseInt(id));
            } else if (back.startsWith("tab=reports") && "open".equals(action)) {
                shiina.mysql.Exec("UPDATE lazer_reports SET reviewed_at = NULL, reviewed_by = NULL WHERE id = ?",
                        Integer.parseInt(id));
            }
        }
        return redirect(res, shiina, "/ap/lazer?" + back);
    }
}

package dev.osunolimits.routes.post;

import java.sql.ResultSet;

import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.modules.utils.AuditLogger;
import dev.osunolimits.routes.ap.api.PubSubHandler.MessageType;
import dev.osunolimits.utils.CommentText;
import dev.osunolimits.utils.Visibility;
import spark.Request;
import spark.Response;

/** POST /api/v1/delete_comment?id=N - players delete their own comments, the staff any. */
public class HandleCommentDelete extends Shiina {

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        String id = req.queryParams("id");
        if (!shiina.loggedIn || id == null || !id.matches("[0-9]{1,9}")) {
            return notFound(res, shiina);
        }
        ResultSet rs = shiina.mysql.Query("SELECT `userid`, `comment` FROM `comments` WHERE `id` = ?", Integer.parseInt(id));
        if (!rs.next()) {
            return notFound(res, shiina);
        }
        int author = rs.getInt("userid");
        String comment = CommentText.plain(rs.getString("comment"));
        boolean own = author == shiina.user.id;
        if (!own && !Visibility.isStaff(shiina)) {
            return notFound(res, shiina);
        }
        shiina.mysql.Exec("DELETE FROM `comments` WHERE `id` = ?", Integer.parseInt(id));
        if (!own) {
            new AuditLogger(shiina.mysql, MessageType.RMCOMMENT).removeComment(shiina.user, author, comment);
        }
        return raw(res, shiina, "ok");
    }
}

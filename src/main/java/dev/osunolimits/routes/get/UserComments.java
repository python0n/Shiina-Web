package dev.osunolimits.routes.get;

import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.modules.utils.SEOBuilder;
import dev.osunolimits.utils.CommentText;
import dev.osunolimits.utils.Visibility;
import spark.Request;
import spark.Response;

/** Everything a player wrote under maps, newest first: /comments?user_id=3, the address TSG Lazer opens from a profile. */
public class UserComments extends Shiina {

    private static final int PAGE_SIZE = 20;

    /** Comments with a map to link to; comments of stable can also be about a whole set. */
    private static final String FROM = "FROM `comments` c JOIN `maps` m ON m.`id` = "
            + "IF(c.`target_type` = 'map', c.`target_id`, (SELECT MIN(s.`id`) FROM `maps` s WHERE s.`set_id` = c.`target_id`)) "
            + "WHERE c.`userid` = ? AND c.`target_type` IN ('map', 'song') ";

    public static int count(ShiinaRequest shiina, int userId) throws Exception {
        ResultSet rs = shiina.mysql.Query("SELECT COUNT(*) " + FROM, userId);
        return rs.next() ? rs.getInt(1) : 0;
    }

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        shiina.data.put("actNav", 0);

        String user = req.queryParams("user_id");
        // 9 digits always fit in an int
        if (user == null || !user.matches("[0-9]{1,9}") || !Visibility.canSee(shiina, Integer.parseInt(user))) {
            return notFound(res, shiina);
        }
        int id = Integer.parseInt(user);
        String pageParam = req.queryParams("page");
        int page = pageParam != null && pageParam.matches("[0-9]{1,6}") ? Math.max(1, Integer.parseInt(pageParam)) : 1;

        ResultSet nameRs = shiina.mysql.Query("SELECT `name` FROM `users` WHERE `id` = ?", id);
        if (!nameRs.next()) {
            return notFound(res, shiina);
        }
        String name = nameRs.getString("name");

        List<Map<String, Object>> comments = new ArrayList<>();
        ResultSet rs = shiina.mysql.Query("SELECT c.`id` AS comment_id, c.`comment`, m.`id`, m.`set_id`, m.`artist`, m.`title`, m.`version` "
                + FROM + "ORDER BY c.`id` DESC LIMIT ? OFFSET ?", id, PAGE_SIZE + 1, (page - 1) * PAGE_SIZE);
        while (rs.next()) {
            Map<String, Object> comment = new HashMap<>();
            comment.put("id", rs.getInt("comment_id"));
            comment.put("text", CommentText.plain(rs.getString("comment")));
            comment.put("map_id", rs.getInt("id"));
            comment.put("set_id", rs.getInt("set_id"));
            comment.put("map", rs.getString("artist") + " - " + rs.getString("title"));
            comment.put("version", rs.getString("version"));
            comments.add(comment);
        }
        boolean next = comments.size() > PAGE_SIZE;
        if (next) {
            comments.remove(PAGE_SIZE);
        }

        shiina.data.put("comments", comments);
        shiina.data.put("commentCount", count(shiina, id));
        shiina.data.put("id", id);
        shiina.data.put("canDelete", (shiina.loggedIn && shiina.user.id == id) || Visibility.isStaff(shiina));
        shiina.data.put("name", name);
        shiina.data.put("page", page);
        shiina.data.put("next", next);
        shiina.data.put("seo", new SEOBuilder(name + " | Comments", ""));
        return renderTemplate("user/comments.html", shiina, res, req);
    }
}

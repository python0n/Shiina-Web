package dev.osunolimits.routes.post;

import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.utils.MapTags;
import spark.Request;
import spark.Response;

/** POST /api/v1/map_tag?map=N&tag=N&add=1 - a vote for a tag of a map, add=0 takes it back. */
public class HandleMapTag extends Shiina {

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        String map = req.queryParams("map"), tag = req.queryParams("tag");
        if (!shiina.loggedIn || map == null || !map.matches("[0-9]{1,9}") || tag == null || !tag.matches("[0-9]{1,6}")) {
            return notFound(res, shiina);
        }
        int mapId = Integer.parseInt(map), tagId = Integer.parseInt(tag);
        if ("1".equals(req.queryParams("add"))) {
            if (!MapTags.all().containsKey(tagId) || !MapTags.canTag(shiina, mapId)) {
                return notFound(res, shiina);
            }
            shiina.mysql.Exec("INSERT IGNORE INTO `lazer_map_tags` (`map_id`, `userid`, `tag_id`) VALUES (?, ?, ?)",
                    mapId, shiina.user.id, tagId);
        } else {
            shiina.mysql.Exec("DELETE FROM `lazer_map_tags` WHERE `map_id` = ? AND `userid` = ? AND `tag_id` = ?",
                    mapId, shiina.user.id, tagId);
        }
        return raw(res, shiina, "ok");
    }
}

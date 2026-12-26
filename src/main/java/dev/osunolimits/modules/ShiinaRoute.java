package dev.osunolimits.modules;

import java.util.HashMap;

import com.google.gson.Gson;

import dev.osunolimits.common.Database;
import dev.osunolimits.common.MySQL;
import dev.osunolimits.main.App;
import dev.osunolimits.models.UserInfoObject;
import dev.osunolimits.modules.utils.I18n;
import dev.osunolimits.modules.utils.SessionBuilder;
import dev.osunolimits.modules.utils.ThemeLoader;
import dev.osunolimits.utils.Auth;
import dev.osunolimits.utils.Auth.User;
import dev.osunolimits.utils.osu.PermissionHelper;
import spark.Request;
import spark.Response;

public class ShiinaRoute {

    private static final Gson gson = new Gson();

    public class ShiinaRequest {
        public MySQL mysql;
        public HashMap<String, Object> data = new HashMap<>();
        public boolean loggedIn = false;
        public Auth.User user;
    }

    public ShiinaRequest handle(Request req, Response res) throws Exception {
        ShiinaRequest request = new ShiinaRequest();
        request.mysql = Database.getConnection();
        request.data.put("loggedUserId", 0);
        if (req.cookie("shiina") != null) {
            String userJson = App.appCache.get("shiina:auth:" + req.cookie("shiina"));

            Auth.SessionUser user = gson.fromJson(userJson, Auth.SessionUser.class);

            if (user != null) {
                SessionBuilder.refresh(req.cookie("shiina"), user, res);
                Auth.User referenceUser = new User();
                String userInfoJson = App.appCache.get("shiina:user:" + user.id);
                UserInfoObject infoObject = gson.fromJson(userInfoJson, UserInfoObject.class);
                referenceUser.id = user.id;
                referenceUser.name = infoObject.name;
                referenceUser.priv = infoObject.priv;
                referenceUser.safe_name = infoObject.safe_name;

                request.loggedIn = true;
                request.user = referenceUser;
                request.data.put("user", referenceUser);
                request.data.put("userPriv", PermissionHelper.Privileges.fromInt(referenceUser.priv));
                request.data.put("loggedUserId", referenceUser.id);
            }
        }
        request.data.put("currentTheme", ThemeLoader.currentTheme);
        request.data.put("assetsUrl", App.env.get("ASSETSURL"));
        request.data.put("apiUrlPub", App.env.get("APIURLPUBLIC"));
        request.data.put("apiUrl", App.env.get("APIURL"));
        request.data.put("c", App.customization);
        request.data.put("turnstilePublic", App.env.get("TURNSTILE_KEY"));
        String asrv = App.env.get("AVATARSRV");
        if (asrv == null || asrv.isBlank()) {
            asrv = "https://a.taksiegra.ovh/avatars";
        }
        request.data.put("avatarServer", asrv);
        request.data.put("assetV", dev.osunolimits.utils.AssetVersion.assets());
        request.data.put("avatarV", dev.osunolimits.utils.AssetVersion.avatars());

        // translations: ${t["key"]} in templates, ${lang} = current language code
        String lang = I18n.detect(req);
        request.data.put("lang", lang);
        request.data.put("t", I18n.messages(lang));
        request.data.put("languages", I18n.languages());
        String query = req.queryString();
        request.data.put("currentPath", req.pathInfo() + (query == null ? "" : "?" + query));

        request.data.put("loggedIn", request.loggedIn);
        request.data.put("videosOn", dev.osunolimits.modules.videos.Recorder.available());
        request.data.put("lazerVisible", dev.osunolimits.utils.LazerRelease.visible(request));
        return request;
    }

}

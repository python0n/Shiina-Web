package dev.osunolimits.api;


import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import dev.osunolimits.common.APIRequest;
import dev.osunolimits.main.App;
import dev.osunolimits.models.UserStatus;
import okhttp3.Request;
import okhttp3.Response;


public class UserStatusQuery {
    private static final Gson gson = new Gson();
    public UserStatus getUserStatus(int id) {
        String url = "/v1/get_player_status?id=" + id;
        Request request = APIRequest.build(url);
        // asked every time: an old answer would say that somebody plays when they do not
        try (Response response = App.sharedClient.newCall(request).execute()) {
            JsonElement element = JsonParser.parseString(response.body().string());
            UserStatus userStatus = gson.fromJson(element, UserStatus.class);
            return userStatus;

        } catch (Exception e) {
            App.log.error("Failed to get User Status", e);
        }
        return null;
    }


}

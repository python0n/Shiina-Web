package dev.osunolimits.routes.get;

import java.nio.file.Files;
import java.nio.file.Path;

import dev.osunolimits.modules.Shiina;
import dev.osunolimits.utils.BanchoData;
import spark.Request;
import spark.Response;

/** Screenshots uploaded from the game (Shift + F12). Bancho saves them, links lead to this domain. */
public class ServeScreenshot extends Shiina {

    @Override
    public Object handle(Request req, Response res) throws Exception {
        String name = req.params("name");
        if (name == null || !name.matches("[a-zA-Z0-9_-]{8}\\.(jpe?g|png)")) {
            res.status(404);
            return "";
        }
        Path file = Path.of(BanchoData.screenshots(), name);
        if (!Files.isRegularFile(file)) {
            res.status(404);
            return "";
        }
        res.type(name.endsWith("png") ? "image/png" : "image/jpeg");
        res.header("X-Content-Type-Options", "nosniff");
        res.header("Cache-Control", "public, max-age=604800");
        Files.copy(file, res.raw().getOutputStream());
        res.raw().getOutputStream().flush();
        return res.raw();
    }
}

package dev.osunolimits.utils;

/** Comments from the website and lazer are saved with &amp;lt; and the like, comments from stable are not. */
public final class CommentText {

    private CommentText() {}

    /** The comment as it was typed. It has to be escaped again when it goes into a page. */
    public static String plain(String saved) {
        return saved.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
    }
}

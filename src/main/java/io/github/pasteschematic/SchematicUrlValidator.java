package io.github.pasteschematic;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure Java URL validation. No network access. */
public final class SchematicUrlValidator {

    public enum Status { VALID, MALFORMED, WRONG_SITE }

    public record Result(Status status, String id) {
        public String pageUrl() {
            return "https://www.minecraft-schematics.com/schematic/" + id + "/";
        }
    }

    private static final Pattern PATH = Pattern.compile("/schematic/([0-9]{1,10})(/download(/action)?)?/?");

    private SchematicUrlValidator() { }

    public static Result validate(String input) {
        URI uri;
        try {
            uri = new URI(input);
        } catch (URISyntaxException e) {
            return new Result(Status.MALFORMED, null);
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || host == null
                || !(scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))) {
            return new Result(Status.MALFORMED, null);
        }
        String lower = host.toLowerCase(Locale.ROOT);
        if (!lower.equals("minecraft-schematics.com") && !lower.equals("www.minecraft-schematics.com")) {
            return new Result(Status.WRONG_SITE, null);
        }
        // HTTPS only, no embedded credentials, no unusual port.
        if (!scheme.equalsIgnoreCase("https") || uri.getRawUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)) {
            return new Result(Status.MALFORMED, null);
        }
        Matcher matcher = PATH.matcher(uri.getRawPath());
        return matcher.matches()
                ? new Result(Status.VALID, matcher.group(1))
                : new Result(Status.MALFORMED, null);
    }
}

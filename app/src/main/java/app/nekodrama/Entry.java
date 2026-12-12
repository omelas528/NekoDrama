package app.nekodrama;

import java.net.URI;
import java.util.Locale;

final class Entry {
    final String title, url;
    Entry(String name, String link) {
        title = name.trim();
        url = link.trim();
        URI uri = URI.create(url);
        if (title.isEmpty() || !"https".equalsIgnoreCase(uri.getScheme())
                || uri.getHost() == null || uri.getUserInfo() != null)
            throw new IllegalArgumentException();
    }
    boolean matches(String query) {
        return title.toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT));
    }
    static int resume(int position, int duration) {
        return duration > 0 && position >= duration - 5000 ? 0 : Math.max(0, position);
    }
}

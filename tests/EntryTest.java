package app.nekodrama;

public class EntryTest {
    public static void main(String[] args) {
        Entry stream = new Entry(" My Show ", " https://example.com/index.m3u8?track=1 ");
        assert stream.title.equals("My Show");
        assert stream.matches(" SHOW ");
        assert !stream.matches("other");
        assert stream.url.endsWith("?track=1");
        for (String link : new String[]{"http://example.com", "file:///tmp/test", "https://user@example.org", "https:/test", "invalid"}) {
            try {
                new Entry("Show", link);
                throw new AssertionError(link);
            } catch (IllegalArgumentException expected) {}
        }
        assert Entry.resume(-10, 60000)==0;
        assert Entry.resume(42000, 60000)==42000;
        assert Entry.resume(55000, 60000)==0;
        System.out.println("Entry tests passed");
    }
}

import java.util.Comparator;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)

public class Article {
    public String uuid;
    public String url;
    public int ord_in_thread;
    public String parent_url;
    public String author;
    public String published;
    public String title;
    public String text;

    public String highlightText;
    public String highlightTitle;
    public String highlightThreadTitle;

    public String language;
    public String sentiment;

    public List<String> categories;
    public List<String> external_links;
    public List<String> external_images;

    public Entities entities;

    public String rating;
    public String crawled;
    public String updated;

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Entities {
        public List<EntityObj> persons;
        public List<EntityObj> organizations;
        public List<EntityObj> locations;
    }
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class EntityObj {
        public String name;
        public String sentiment;
    }


    public Article() {
    }

    public Article(String uuid, String title, String author, String url, String text, String published, String language, List<String> categories) {
        this.uuid = uuid;
        this.title = title;
        this.author = author;
        this.url = url;
        this.text = text;
        this.published = published;
        this.language = language;
        this.categories = categories;
    }

    public static final Comparator<Article> comparator = new Comparator<Article>() {
        @Override
        public int compare(Article a1, Article a2) {

            // if nulls
            String p1 = (a1.published == null ? "" : a1.published);
            String p2 = (a2.published == null ? "" : a2.published);

            // ordering by published
            int cmp = p2.compareTo(p1);
            if (cmp != 0) return cmp;

            //  tiebreaker is uuid
            String u1 = (a1.uuid == null ? "" : a1.uuid);
            String u2 = (a2.uuid == null ? "" : a2.uuid);

            return u1.compareTo(u2);
        }
    };


}

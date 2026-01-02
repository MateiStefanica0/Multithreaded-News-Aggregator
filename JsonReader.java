import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.type.TypeReference;

import java.io.File;
import java.util.List;

public class JsonReader {
    private static final ObjectMapper mapper = new ObjectMapper();

    public static List<Article> readArticles(String path) throws Exception {
        return mapper.readValue(new File(path), new TypeReference<List<Article>>() {});
    }
}

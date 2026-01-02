import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.atomic.AtomicInteger;

public class Tema1 {
    private static int nrThreads;
    private String articlesinput; // file for articles
    private String auxliaryinput; // file for additional data
    public static Integer nrOfArticles;

    public static List<Worker> workers = new ArrayList<>();

    public static AtomicInteger totalArticlesParsed = new AtomicInteger(0);

    //  Conc HashMaps for storing and removing duplicates
    public static ConcurrentHashMap<String, Article> articlesMapByName = new ConcurrentHashMap<>();
    public static ConcurrentHashMap<String, Article> articlesMapById= new ConcurrentHashMap<>();

    // auxiliary files path
    public String pathToLanguages;
    public String pathToCategories;
    public String pathToLinkingWords;

    // auxiliary files
    public static List<String>  categoriesList = new ArrayList<>();
    public static List<String> languagesList = new ArrayList<>();
    public static List<Article> articlesList = Collections.synchronizedList(new ArrayList<>());


    // because i only have to create the categories files that are not empty, i will create a Bool Map to see which categories were found
    public static ConcurrentHashMap<String, Boolean> categoriesPresentMap = new ConcurrentHashMap<>();
    public static ConcurrentHashMap<String, Boolean> languagesPresentMap = new ConcurrentHashMap<>();


    // for the languages i need to insert them into the files ordered by uuid, so i will create a HashMap of ConcurrentSkipListSets, and only after creating the sets i will write in the files
    public static ConcurrentHashMap<String, ConcurrentSkipListSet<String>>  articlesByLanguageMap = new ConcurrentHashMap<>();
    public static ConcurrentHashMap<String, ConcurrentSkipListSet<String>> articlesByCategoryMap = new ConcurrentHashMap<>();

    // for keeping track of the invalid articles (the duplicate ones)
    public static ConcurrentSkipListSet<String> invalidUuids = new ConcurrentSkipListSet<>();

    public static ConcurrentHashMap<String, String> originalCategoryNames = new ConcurrentHashMap<>();

    // for the global file, i want a Data Structure that can make the insertions ordered and be thread safe, aka a ConcurrentSkipListSet with a custom comparator
    public static ConcurrentSkipListSet<Article>  articlesForGlobalFile = new ConcurrentSkipListSet<>(Article.comparator);

    // i will make a list of the linking words and does not have to be thread safe, as  threads will only read from it
    public static Set<String> linkingWordsSet = new HashSet<>();

    // for the word indexing i need a List  of articles in english
    public static List<Article> listOfArticlesInEnglish = Collections.synchronizedList(new ArrayList<>());


    public static Integer nrOfDuplicateArticles;
    public static Integer nrOfUniqueArticles;
    public static String bestAuthor;
    public static Integer bestAuthorCount;
    public static String topLanguage;
    public static Integer topLanguageCount;

    public static String topCategory;
    public static Article mostRecentArticle;
    public static String topWord;
    public static Integer topWordCount;


    // barriers
    public static CyclicBarrier barrierForParsing;
    public static CyclicBarrier barrierForCategories;
    public static CyclicBarrier barrierForLanguagesInsertions;
    public static CyclicBarrier barrierForLanguagesWriting;

    public static CyclicBarrier barrierForGlobalInsertions;
    public static CyclicBarrier barrierForGlobalWriting;

    public static CyclicBarrier barrierForCreatingArticlesInEnglishList;
    public static CyclicBarrier barrierForCountingWords;
    public static CyclicBarrier barrierForWritingWords;

    public static CyclicBarrier barrierAfterCleanup;

    public static CyclicBarrier barrierForAuthorsIndexing;


    // because the files have paths releative to where they are located
    public static String outputBasePath;


    public static List<String> jsons = new ArrayList<>();


    // HashMap of out files for the categories, with the key being the category name
    public static ConcurrentHashMap<String, String> outFilesMapForCategories = new ConcurrentHashMap<>();

    // idem, for languages
    public static ConcurrentHashMap<String, BufferedWriter> writersMapForLanguages = new ConcurrentHashMap<>();

    // i want a hashmap for keeping track od the occurrences of words,
    public static ConcurrentHashMap<String, Integer> wordOccurrencesMap = new ConcurrentHashMap<>();

    // i will have a similar hashmap for authors
    public static ConcurrentHashMap<String, Integer> authorArticlesMap = new ConcurrentHashMap<>();

    // i need a hashmap for counting how many articles are in each category
    public static ConcurrentHashMap<String, Integer> categoryArticlesMap = new ConcurrentHashMap<>();



    public void parseArticles() {
        try (BufferedReader br = new BufferedReader(new FileReader(articlesinput))) {

            // number of jsons
            Tema1.nrOfArticles = Integer.parseInt(br.readLine().trim());

            // the directory where the file is
            File baseDir = new File(articlesinput).getParentFile();

            for (int i = 0; i < Tema1.nrOfArticles; i++) {
                // the path of the file that i need
                String relPath = br.readLine().trim();

                // concatenation of the 2 paths
                String fullPath = new File(baseDir, relPath).getPath();

                jsons.add(fullPath);
            }

        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void parseAuxFiles() {
        try (BufferedReader br = new BufferedReader(new FileReader(auxliaryinput))) {
            // useless in this case, as there are always 3 files
            int n = Integer.parseInt(br.readLine().trim());
            // the path to the aux file
            File baseDir = new File(auxliaryinput).getParentFile();

            // the paths from the aux file to the actual files
            String langRel = br.readLine().trim();
            String catRel  = br.readLine().trim();
            String linkRel = br.readLine().trim();

            // concatenating the paths
            this.pathToLanguages   = new File(baseDir, langRel).getPath();
            this.pathToCategories  = new File(baseDir, catRel).getPath();
            this.pathToLinkingWords= new File(baseDir, linkRel).getPath();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void parseCategories() {
        try (BufferedReader br = new BufferedReader(new FileReader(this.pathToCategories))) {
            int n = Integer.parseInt(br.readLine().trim());
            for (int i = 0; i < n; i++) {

                // the category name as it is
                String raw = br.readLine().trim();

                //  the categories lis in the normalized form
                String norm = normalizeCategory(raw);

                categoriesList.add(norm);
                originalCategoryNames.put(norm, raw);

            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    static String normalizeCategory(String category) {
        category = category.toLowerCase().trim();

        // replacing anything that is not a letter or a number with _
        category = category.replaceAll("[^a-z0-9]+", "_");

        return category;
    }

    public void parseLanguages() {
        try (BufferedReader br = new BufferedReader(new FileReader(this.pathToLanguages))) {
            // number of languages
            int n = Integer.parseInt(br.readLine().trim());
            for (int i = 0; i < n; i++) {
                String language = br.readLine().trim();
                languagesList.add(language);
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void parseLinkingWords() {
        try (BufferedReader br = new BufferedReader(new FileReader(this.pathToLinkingWords))) {
            int n = Integer.parseInt(br.readLine().trim());
            for (int i = 0; i < n; i++) {
                String w = br.readLine().trim().toLowerCase();
                linkingWordsSet.add(w);
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }


    public static void main(String[] args) {
        Tema1 tema1 = new Tema1();

        // parsing inline arguments

        Tema1.nrThreads = Integer.parseInt(args[0]);
        tema1.articlesinput = args[1];
        tema1.auxliaryinput = args[2];

        // the directory where the out files will be placed
        // initially i thought it was somewhere else, but i will leave this manner of coding for clarity
        Tema1.outputBasePath = ".";


        // parse aux files
        tema1.parseAuxFiles();

        // parse articles
        tema1.parseArticles();

        // parse categories
        tema1.parseCategories();

        // parse languages
        tema1.parseLanguages();

        // parse linking words
        tema1.parseLinkingWords();


        // prepare out files for categories
        for (int i = 0; i < Tema1.categoriesList.size(); i++) {

            // here i wil also initialize the categoriesPresentMap to False
            Tema1.categoriesPresentMap.put(categoriesList.get(i), false);

            String norm = Tema1.categoriesList.get(i);
            String outFileName = Tema1.originalCategoryNames.get(norm) + ".txt";

            outFilesMapForCategories.put(Tema1.categoriesList.get(i), outFileName);

            articlesByCategoryMap.put(Tema1.categoriesList.get(i), new ConcurrentSkipListSet<>());
        }

        // each thread will read an article, and check to see if the category is in the list, if that's the case, the thread will acquire the lock for the BufferedWriter and will write to the file

        // i will now to a very similar process for languages
        for (int i = 0; i < Tema1.languagesList.size(); i++) {
            // initializing the languagesPresentMap
            Tema1.languagesPresentMap.put(Tema1.languagesList.get(i), false);

            String outFileName = Tema1.languagesList.get(i) + ".txt";

            // initializing the ConcSkipLists
            articlesByLanguageMap.put(Tema1.languagesList.get(i), new ConcurrentSkipListSet<String>());

            // each out file will have its own buffered writer
            try {
                File f = new File(Tema1.outputBasePath, outFileName);
                BufferedWriter writer = new BufferedWriter(new FileWriter(f, false));


                // i will store the writers in a map similar to the categories one
                // but for languages
                writersMapForLanguages.put(Tema1.languagesList.get(i), writer);
            } catch (FileNotFoundException e) {
                throw new RuntimeException(e);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }

        // initializing the data structures for the statistics
        for (String category : categoriesList) {
            categoryArticlesMap.put(category, 0);
        }



        // init the barriers
        barrierForParsing = new CyclicBarrier(Tema1.nrThreads);
        barrierForCategories = new CyclicBarrier(Tema1.nrThreads);
        barrierForLanguagesInsertions = new CyclicBarrier(Tema1.nrThreads);
        barrierForLanguagesWriting = new CyclicBarrier(Tema1.nrThreads);

        barrierForGlobalInsertions = new CyclicBarrier(Tema1.nrThreads);
        barrierForGlobalWriting = new CyclicBarrier(Tema1.nrThreads);

        barrierForCreatingArticlesInEnglishList = new CyclicBarrier(Tema1.nrThreads);
        barrierForCountingWords = new CyclicBarrier(Tema1.nrThreads);
        barrierForWritingWords = new CyclicBarrier(Tema1.nrThreads);

        barrierForAuthorsIndexing = new CyclicBarrier(Tema1.nrThreads);

        barrierAfterCleanup = new CyclicBarrier(Tema1.nrThreads);



        // launching the threads
        for (int i = 0; i < Tema1.nrThreads; i++) {
            Worker worker = new Worker(i, Tema1.nrThreads);
            workers.add(worker);
            worker.start();
        }

        // joining the threads
        for (Worker w : workers) {
            try {
                w.join();
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
        }
    }
}
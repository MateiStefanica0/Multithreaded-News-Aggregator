import java.io.*;
import java.util.*;
import java.util.concurrent.BrokenBarrierException;

public class Worker extends Thread {
    private int id;
    private int nrThreads;

    public Worker(int id, int nrThreads) {
        this.id = id;
        this.nrThreads = nrThreads;
    }

    @Override
    public void run() {

        // STEP 1: PARSING AND REMOVING DUPLICATES


        // firstly, each thread will parse its json files
        int start = id * ((Tema1.nrOfArticles + nrThreads - 1) / nrThreads);
        int end = Math.min(start + (Tema1.nrOfArticles + nrThreads - 1) / nrThreads, Tema1.nrOfArticles);

        // parsing the json files from start to end
        for (int i = start; i < end; i++) {
            // while parsing, the threads will also include the articles in the HashMaps, if they are not duplicates
            String jsonFile = Tema1.jsons.get(i);
            try {
                List<Article> listOfArticles = JsonReader.readArticles(jsonFile);
                // got the list from the file
                for (int j = 0; j < listOfArticles.size(); j++) {

                    Article article = listOfArticles.get(j);
                    // i have to check if the article isn't already in any of the  maps

                    // one option is to use synchronized on the whole check, but that would essentially make the insertions seriallized
                    // therefore, i will first check one map and only if the check returns false (not present) i will check the other one.
                    Tema1.totalArticlesParsed.incrementAndGet();

                    // uuid duplicate
                    Article old1 = Tema1.articlesMapById.putIfAbsent(article.uuid, article);
                    if (old1 != null) {
                        // marking the article as invalid
                        Tema1.invalidUuids.add(old1.uuid);
                        continue;
                    }

                    // title duplicate
                    Article old2 = Tema1.articlesMapByName.putIfAbsent(article.title, article);
                    if (old2 != null) {
                        // marking the article as invalid in both maps
                        Tema1.invalidUuids.add(old2.uuid);
                        continue;
                    }
                    // valid article, adding to the final list
                    Tema1.articlesList.add(article);
                    //  added the article in both hashmaps
                }

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }

        // done parsing, now  the threads will wait for the others to finish
        try {
            Tema1.barrierForParsing.await();

        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } catch (BrokenBarrierException e) {
            throw new RuntimeException(e);
        }

        if (id == 0) {
            //  building a new list based on the filtered articles
            List<Article> filtered = new ArrayList<>();

            for (Article a : Tema1.articlesList) {
                if (Tema1.invalidUuids.contains(a.uuid)) {
                    continue;
                }
                filtered.add(a);
            }

            //  replacing the old list with the new filtered one
            Tema1.articlesList = filtered;

            // this thread will also manage the statistics
            Tema1.nrOfUniqueArticles = Tema1.articlesList.size();
            Tema1.nrOfDuplicateArticles = Tema1.totalArticlesParsed.get() - Tema1.nrOfUniqueArticles;
        }


        try {
            Tema1.barrierAfterCleanup.await();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }


        // now all the threads have finished parsing

        // now the parsing and removing the duplicates is done

        // STEP 2: CATEGORIES

        // i will divide the articles for the threads to process and, as mentioned in main, each thread will take the following steps:
        // find the category of the article
        // check if the category is of interest
        // if so, the thread will try to acquire the lock for the BufferedWriter and append the article in the file

        start = id * ((Tema1.articlesList.size() + nrThreads - 1) / nrThreads);
        end = Math.min(start + ((Tema1.articlesList.size() + nrThreads - 1) / nrThreads), Tema1.articlesList.size());


        for (int i = start; i < end; i++) {
            // get the article
            Article a = Tema1.articlesList.get(i);
            // iterating over the categories
            HashSet<String> seenCategories = new HashSet<>();

            for (String category : a.categories) {
                category = Tema1.normalizeCategory(category);
                if (Tema1.categoriesList.contains(category) && seenCategories.add(category)) {

                    Tema1.categoriesPresentMap.put(category, true);
                    Tema1.articlesByCategoryMap.get(category).add(a.uuid);

                }
            }
        }

        try {
            Tema1.barrierForCategories.await();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } catch (BrokenBarrierException e) {
            throw new RuntimeException(e);
        }





        if (this.id == 0) {
            for (String category : Tema1.categoriesList) {

                // category is normalized lowercase
                String fileName = Tema1.originalCategoryNames.get(category).replace(" ", "_").replace(",", "") + ".txt";

                // if the file is empty, remove it
                if (!Tema1.categoriesPresentMap.get(category)) {
                    new java.io.File(Tema1.outputBasePath, fileName).delete();
                    continue;
                }

                File file = new File(Tema1.outputBasePath, fileName);
                try (BufferedWriter writer = new BufferedWriter(new FileWriter(file, false))) {

                    for (String uuid : Tema1.articlesByCategoryMap.get(category)) {
                        writer.write(uuid + "\n");
                    }
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }
            for (String cat : Tema1.categoriesList) {
                Tema1.categoryArticlesMap.put(cat, Tema1.articlesByCategoryMap.get(cat).size());
            }

        }


        // STEP 3: LANGUAGES
        start = id *  ((Tema1.articlesList.size() + nrThreads - 1) / nrThreads);
        end = Math.min(start +  (Tema1.articlesList.size() + nrThreads - 1) / nrThreads, Tema1.articlesList.size());


        // the process will be similar to the one above
        for (int i = start; i < end; i++) {
            // get the article
            Article a = Tema1.articlesList.get(i);
            String language = a.language;

            // if the language is in the list
            if (Tema1.languagesList.contains(language)) {
                // i will insert the uuid in the skip list
                Tema1.articlesByLanguageMap.get(language).add(a.uuid);
                // this is also thread safe
            }
        }

        // wait fot al threads to finish inserting
        try {
            Tema1.barrierForLanguagesInsertions.await();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } catch (BrokenBarrierException e) {
            throw new RuntimeException(e);
        }

        // now the threads will write to the language files
        int startLang = id * ((Tema1.languagesList.size() + nrThreads - 1) / nrThreads);
        int endLang = Math.min(startLang + ((Tema1.languagesList.size() + nrThreads - 1) / nrThreads), Tema1.languagesList.size());


        for (int i = startLang; i < endLang; i++) {
            String language = Tema1.languagesList.get(i);
            BufferedWriter writer = Tema1.writersMapForLanguages.get(language);

            // the language file contains at least one article
            if (!Tema1.articlesByLanguageMap.get(language).isEmpty()) {
                // in this case i will write to the file and also close it
                // i don't have to worry about race conditions, because i have divided the languages between the threads
                Tema1.languagesPresentMap.put(language, true);
                for (String uuid : Tema1.articlesByLanguageMap.get(language)) {
                    try {
                        writer.write(uuid + "\n");
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                }

            } else {
                // there were no articles for the language, so i will close the writer and delete the file
                try {
                    writer.close();
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
                java.io.File file = new java.io.File(Tema1.outputBasePath, language + ".txt");
                file.delete();
            }
        }

        try {
            Tema1.barrierForLanguagesWriting.await();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } catch (BrokenBarrierException e) {
            throw new RuntimeException(e);
        }

        if (id == 0) {
            for (String language : Tema1.languagesList) {
                try { Tema1.writersMapForLanguages.get(language).close(); }
                catch (IOException e) { throw new RuntimeException(e); }
            }
        }

        // STEP 4: GLOBAL FILE

        // i will use the same start and end and all threads will unfortunately insert in the same structure, so the process is almost serialized, but still better than inserting in different
        // files and concatinating
        start = id * ((Tema1.articlesList.size() + nrThreads - 1) / nrThreads);
        end = Math.min(start + ((Tema1.articlesList.size() + nrThreads - 1) / nrThreads), Tema1.articlesList.size());
        for (int i = start; i < end; i++) {
            Article a = Tema1.articlesList.get(i);
            Tema1.articlesForGlobalFile.add(a);
        }

        // waiting for all the threads to finish inserting
        try {
            Tema1.barrierForGlobalInsertions.await();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } catch (BrokenBarrierException e) {
            throw new RuntimeException(e);
        }

        // the id0 thread will write
        if (this.id == 0) {

            // for the statistics
            if (!Tema1.articlesForGlobalFile.isEmpty()) {
                Tema1.mostRecentArticle = Tema1.articlesForGlobalFile.first();
            } else {
                Tema1.mostRecentArticle = null;
            }


            // writing to the global file
            BufferedWriter writer;
            try {
                File f = new File(Tema1.outputBasePath, "all_articles.txt");
                writer = new BufferedWriter(new FileWriter(f));


                for (Article a : Tema1.articlesForGlobalFile) {
                    writer.write(a.uuid + " " + a.published + "\n");
                }
                writer.close();
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }

        try {
            Tema1.barrierForGlobalWriting.await();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } catch (BrokenBarrierException e) {
            throw new RuntimeException(e);
        }

        // STEP 5: WORD INDEXING
        // i only care about the english articles, so instead of searching for them again, i will get the uuids from the language map (transformed into a List) and find the article per sais from the id map
        // i will divide this work among threads and i will use a hashMap with the key as the word and the value as the number of articles it appears in

        // create the list

        if (id == 0) {
            // this thread will create the list of articles in english
            HashSet<String> seen = new HashSet<>();
            for (String uuid : Tema1.articlesByLanguageMap.get("english")) {
                // usign the previously created id map
                if (seen.add(uuid)) {
                    Article a = Tema1.articlesMapById.get(uuid);
                    if (a != null)
                        Tema1.listOfArticlesInEnglish.add(a);
                }
            }
        }
        try {
            Tema1.barrierForCreatingArticlesInEnglishList.await();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } catch (BrokenBarrierException e) {
            throw new RuntimeException(e);
        }
        // now i can process them

        start = id * ((Tema1.listOfArticlesInEnglish.size() + nrThreads - 1) / nrThreads);
        end = Math.min(start + ((Tema1.listOfArticlesInEnglish.size() + nrThreads - 1) / nrThreads), Tema1.listOfArticlesInEnglish.size());


        for (int i = start; i < end; i++) {
            // get the article
            Article a = Tema1.listOfArticlesInEnglish.get(i);
            // get the text
            String text = a.text;
            // i will process the text:

            // make it all lowercare
            // 1. lowercase
            text = text.toLowerCase();

            // 2. split by spaces
            String[] rawWords = text.split("\\s+");

            // 3. processing each word
            Set<String> knownWords = new HashSet<>();

            for (String w : rawWords) {
                // removing all non-letters
                w = w.replaceAll("[^a-z]", "");

                if (w.isEmpty()) {
                    // invalid word
                    continue;
                }
                if (Tema1.linkingWordsSet.contains(w)){
                    // the word is a linking word
                    continue;
                }

                if (knownWords.add(w)) {
                    // adding the word
                    Tema1.wordOccurrencesMap.merge(w, 1, Integer::sum);
                }
            }

        }



        try {
            Tema1.barrierForCountingWords.await();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } catch (BrokenBarrierException e) {
            throw new RuntimeException(e);
        }

        // now i have the hashmap with the word and their occurences
        if (id == 0) {
            // this thread will sort and write to the file
            // creating list o i can sort it
            List<Map.Entry<String, Integer>> list = new ArrayList<>(Tema1.wordOccurrencesMap.entrySet());
            list.sort((e1, e2) -> {
                        if (Integer.compare(e2.getValue(), e1.getValue()) != 0) {
                            return Integer.compare(e2.getValue(), e1.getValue());
                        } else {
                            return e1.getKey().compareTo(e2.getKey());
                        }
                    }
            );

            // now the list is sorted, i will write to the file
            try {
                File f = new File(Tema1.outputBasePath, "keywords_count.txt");
                BufferedWriter writer = new BufferedWriter(new FileWriter(f));


                for (Map.Entry<String, Integer> entry : list) {
                    writer.write(entry.getKey() + " " + entry.getValue() + "\n");
                }
                writer.close();
            } catch (IOException e) {
                throw new RuntimeException(e);
            }

        }

        try {
            Tema1.barrierForWritingWords.await();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } catch (BrokenBarrierException e) {
            throw new RuntimeException(e);
        }

        // STEP 6: REPORTS

        // STEP 6.1: BEST AUTHOR

        start = id * (Tema1.articlesList.size() + nrThreads - 1) / nrThreads;
        end = Math.min(start + (Tema1.articlesList.size() + nrThreads - 1) / nrThreads, Tema1.articlesList.size());


        for (int i = start; i < end; i++) {
            Article a = Tema1.articlesList.get(i);
            String author = a.author;
            // check if the author is already in the map
            // the author already exists, i will increment its value
            Tema1.authorArticlesMap.merge(author, 1, Integer::sum);

        }

        try {
            Tema1.barrierForAuthorsIndexing.await();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } catch (BrokenBarrierException e) {
            throw new RuntimeException(e);
        }




        if (this.id == 0) {
            // this thread will manage the statistics

            // i have already calculated the number of unique and duplicate articles

            // i have to find the best author

            // i have already previously indexed the authors, now i will sort them

            // creating a list so i can sort
            List<Map.Entry<String, Integer>> authors = new ArrayList<>(Tema1.authorArticlesMap.entrySet());

            authors.sort((a, b) -> {
                if ( Integer.compare(b.getValue(), a.getValue()) != 0) {
                    return Integer.compare(b.getValue(), a.getValue());
                }
                else {
                    return a.getKey().compareTo(b.getKey());
                }
            });

            // now i just have to get the first element
            Tema1.bestAuthor = authors.get(0).getKey();
            Tema1.bestAuthorCount = authors.get(0).getValue();

            // for the best language, i will will use the map from 2 and find the one with the most articles
            Tema1.topLanguage = "";
            Tema1.topLanguageCount = -1;
            for (String language : Tema1.languagesList) {
                int size = Tema1.articlesByLanguageMap.get(language).size();
                if (size > Tema1.topLanguageCount) {
                    Tema1.topLanguageCount = size;
                    Tema1.topLanguage = language;
                } else if (size == Tema1.topLanguageCount) {
                    // i will check lexicographically
                    if (language.compareTo(Tema1.topLanguage) < 0) {
                        Tema1.topLanguage = language;
                    }
                }
            }

            // i will do something similar for the top category
            Tema1.topCategory = null;
            int max = -1;

            for (var entry : Tema1.categoryArticlesMap.entrySet()) {
                String category = entry.getKey();
                int count = entry.getValue();

                if (count > max || (count == max && (Tema1.topCategory == null || category.compareTo(Tema1.topCategory) < 0))) {
                    max = count;
                    Tema1.topCategory = category;
                }
            }

            // i already have the most recent article

            List<Map.Entry<String, Integer>> words = new ArrayList<>(Tema1.wordOccurrencesMap.entrySet());

            words.sort((a, b) -> {
                int cmp = Integer.compare(b.getValue(), a.getValue());
                if (cmp != 0) return cmp;
                return a.getKey().compareTo(b.getKey());
            });

            Tema1.topWord = words.get(0).getKey();
            Tema1.topWordCount = words.get(0).getValue();

            // no i can write to the file

            BufferedWriter writer;
            try {
                File f = new File(Tema1.outputBasePath, "reports.txt");
                writer = new BufferedWriter(new FileWriter(f));


                writer.write(("duplicates_found - " + Tema1.nrOfDuplicateArticles + "\n"));
                writer.write(("unique_articles - " + Tema1.nrOfUniqueArticles + "\n"));
                writer.write(("best_author - " + Tema1.bestAuthor +  " " + Tema1.bestAuthorCount +  "\n"));
                writer.write(("top_language - " + Tema1.topLanguage + " " + Tema1.topLanguageCount +"\n"));
                // the category has to be transformed back to its original form
                String originalTopCat = Tema1.originalCategoryNames.get(Tema1.topCategory).replace(" ", "_").replace(",", "");

                writer.write("top_category - " + originalTopCat + " " + Tema1.categoryArticlesMap.get(Tema1.topCategory) + "\n");

                writer.write("most_recent_article - " + Tema1.mostRecentArticle.published + " " + Tema1.mostRecentArticle.url + "\n");


                writer.write(("top_keyword_en - " + Tema1.topWord + " " + Tema1.topWordCount + "\n"));
                writer.close();
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }

}
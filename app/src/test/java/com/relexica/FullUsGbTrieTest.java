package com.relexica;

import com.relexica.game.Board;
import com.relexica.game.FourByFourBoard;
import com.relexica.lang.EnglishGB;
import com.relexica.lang.EnglishUS;
import com.relexica.lang.Language;

import net.healeys.trie.Solution;
import net.healeys.trie.StringTrie;
import net.healeys.trie.Trie;
import net.healeys.trie.WordFilter;

import org.junit.Ignore;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class FullUsGbTrieTest extends TrieTest {

    private static final Board BOARD = new FourByFourBoard(new String[]{"r", "qu", "o", "s", "w", "n", "o", "a", "t", "v", "d", "g", "n", "p", "u", "i",});

    // Common words any English dictionary contains and that are formable on
    // BOARD. We assert these are present rather than an exact word list, so the
    // test survives regeneration of the bundled dictionary.
    private static final String[] SANITY_WORDS = {"dog", "god", "son", "sad", "gas", "nod", "dos"};

    @Test
    public void testLoadingCompressedTries() throws IOException {
        assertShippedTrieSolves(new EnglishUS());
        assertShippedTrieSolves(new EnglishGB());
    }

    private static void assertShippedTrieSolves(Language language) throws IOException {
        InputStream stream = FullUsGbTrieTest.class.getClassLoader().getResourceAsStream(language.getTrieFileName());
        Trie trie = new StringTrie.Deserializer().deserialize(stream, BOARD, language);

        Map<String, List<Solution>> solutions = trie.solver(BOARD, new WordFilter.MinLength(3));

        assertFalse("Solver found no words for " + language.getName(), solutions.isEmpty());

        for (String word : SANITY_WORDS) {
            assertTrue(language.getName() + " trie should find \"" + word + "\"", solutions.containsKey(word));
        }

        // Every returned solution must round-trip to its word and sit on the board.
        for (Map.Entry<String, List<Solution>> entry : solutions.entrySet()) {
            Solution solution = entry.getValue().get(0);
            assertEquals(entry.getKey(), solution.getWord());
            assertTrue("Solution for \"" + entry.getKey() + "\" has no board positions",
                    solution.getPositions().length > 0);
        }
    }

    @Test
    @Ignore("Used to test performance optimizations. Remove @Ignore to use it.")
    public void testSolverPerformance() throws IOException {
        Language language = new EnglishUS();
        InputStream stream = FullUsGbTrieTest.class.getClassLoader().getResourceAsStream(language.getTrieFileName());
        Trie trie = new StringTrie.Deserializer().deserialize(stream, BOARD, language);
        long startTime = System.currentTimeMillis();
        trie.solver(BOARD, new WordFilter.MinLength(3));
        long totalTime = (System.currentTimeMillis() - startTime);
        fail("Took " + totalTime + "ms");
    }

    @Test
    public void testStringTrieUsDictionary() {
        testFullDictionary(new EnglishUS(), new StringTrie(new EnglishUS()));
    }

    @Test
    public void testStringTrieGbDictionary() {
        testFullDictionary(new EnglishGB(), new StringTrie(new EnglishGB()));
    }

    // Adding every word from the bundled dictionary to a fresh trie must make
    // all of them findable (a round-trip property, independent of word count).
    private void testFullDictionary(Language language, Trie trie) {
        String[] words = readDictionary(language);
        assertTrue(language.getName() + " dictionary unexpectedly small: " + words.length, words.length > 1000);

        addWords(trie, words);

        assertTrieMatches("After adding entire " + language.getName() + " dictionary to a new Trie", trie, words, null);
    }

    static String[] readDictionary(Language language) {
        try {
            List<String> words = new ArrayList<>(80000);
            InputStream stream = FullUsGbTrieTest.class.getClassLoader().getResourceAsStream(language.getDictionaryFileName());
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream));
            String line = reader.readLine();
            while (line != null) {
                words.add(line);
                line = reader.readLine();
            }
            String[] wordsArray = new String[words.size()];
            words.toArray(wordsArray);
            return wordsArray;
        } catch (IOException e) {
            fail();
            throw new RuntimeException(e);
        }
    }

}

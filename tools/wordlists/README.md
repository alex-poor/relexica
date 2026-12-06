# Word-list pipeline

Regenerates a language's `assets/dictionaries/dictionary.<name>.txt` from maintained
upstream sources. One named authority per language; nothing is hand-maintained.
See `docs/WORD_LISTS.md` for the policy and per-language sources.

## Per language (example: German, name `de_DE`)
```sh
# 1. Validity feed: Hunspell dictionary (wooorm/dictionaries)
curl -L -o de.dic https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/de/index.dic
curl -L -o de.aff https://raw.githubusercontent.com/wooorm/dictionaries/main/dictionaries/de/index.aff

# 2. Common-word pool: FrequencyWords top-50k
curl -L -o de_50k.txt https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/de/de_50k.txt

# 3. Keep only frequency words the Hunspell dict accepts
awk '{print $1}' de_50k.txt | hunspell -d ./de -G > de_valid.txt

# 4. Reduce to the language's scored alphabet + length 3-9 (reads the tile scores
#    from the Language subclass, so every kept character has a tile score)
python3 tools/wordlists/clean_from_class.py \
  libraries/trie/src/main/java/com/serwylo/lexica/lang/GermanDe.java \
  de_valid.txt assets/dictionaries/dictionary.de_DE.txt

# 5. Regenerate the trie + letter distribution
./gradlew --rerun-tasks buildDictionary_de_DE analyseLanguage_de_DE
```

Polish uses the SJP.PL game list (https://sjp.pl/slownik/growy/) as its validity feed
instead of Hunspell. Esperanto has no frequency list, so it uses its full Hunspell form
list (`unmunch eo.dic eo.aff`) as the pool.

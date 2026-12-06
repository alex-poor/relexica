package com.serwylo.lexica.lang;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class Esperanto extends Language {

    private static final Map<String, Integer> letterPoints = new HashMap<>();

    static {
        // Approximate Esperanto letter values — common letters low, rare high.
        letterPoints.put("a", 1);
        letterPoints.put("e", 1);
        letterPoints.put("i", 1);
        letterPoints.put("o", 1);
        letterPoints.put("n", 1);
        letterPoints.put("r", 1);
        letterPoints.put("s", 1);
        letterPoints.put("t", 1);
        letterPoints.put("l", 1);
        letterPoints.put("k", 1);
        letterPoints.put("d", 2);
        letterPoints.put("m", 2);
        letterPoints.put("p", 2);
        letterPoints.put("u", 2);
        letterPoints.put("b", 3);
        letterPoints.put("c", 3);
        letterPoints.put("g", 3);
        letterPoints.put("v", 3);
        letterPoints.put("f", 4);
        letterPoints.put("h", 4);
        letterPoints.put("j", 4);
        letterPoints.put("ĉ", 5);
        letterPoints.put("ĝ", 5);
        letterPoints.put("ŝ", 5);
        letterPoints.put("ŭ", 5);
        letterPoints.put("z", 5);
        letterPoints.put("ĵ", 8);
        letterPoints.put("ĥ", 10);
    }

    @Override
    public boolean isBeta() {
        return true;
    }

    @Override
    public Locale getLocale() {
        return new Locale("eo");
    }

    @Override
    public String getName() {
        return "eo";
    }

    @Override
    public String toDisplay(String value) {
        return value.toUpperCase(getLocale());
    }

    @Override
    public String toRepresentation(String value) {
        return value;
    }

    @Override
    public String applyMandatorySuffix(String value) {
        return value;
    }

    @Override
    protected Map<String, Integer> getLetterPoints() {
        return letterPoints;
    }

    @Override
    public String getDefinitionUrl() {
        return getWiktionaryDefinitionUrl("eo");
    }
}

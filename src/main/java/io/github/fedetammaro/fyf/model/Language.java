package io.github.fedetammaro.fyf.model;

/**
 * Language of a question or of a whole game. Lower case on purpose: the same
 * value is used in the database, in JSON, in URLs, in the browser and in the
 * name of the sample file ({@code questions-seed-<language>.txt}).
 */
public enum Language {
    it, en
}

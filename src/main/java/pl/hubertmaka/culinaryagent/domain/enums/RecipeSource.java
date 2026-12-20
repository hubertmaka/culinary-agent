package pl.hubertmaka.culinaryagent.domain.enums;

/**
 * Enum representing the source of a recipe.
 */
public enum RecipeSource {
    URL("url", 10_000),
    /**
     * The limit fits a 10 MB photo encoded as Base64 with a data URL prefix. It stays below the 20 MB that
     * Gemini accepts for a request with inline images and the 20,000,000 characters Jackson reads into one string.
     */
    IMAGE("image", 14_000_000),
    TEXT("text", 10_000);

    /** The string representation of the recipe source. */
    private final String source;
    /** The maximum number of characters accepted as content from this source. */
    private final int maxContentLength;

    /**
     * Constructs a RecipeSource enum with the specified string representation and content limit.
     *
     * @param source the string representation of the recipe source
     * @param maxContentLength the maximum number of characters accepted as content from this source
     */
    RecipeSource(String source, int maxContentLength) {
        this.source = source;
        this.maxContentLength = maxContentLength;
    }

    /** Returns the string representation of the recipe source. */
    public String getSource() { return source; }

    /** Returns the maximum number of characters accepted as content from this source. */
    public int getMaxContentLength() { return maxContentLength; }
}

package miniregex;

/**
 * Thrown when a pattern cannot be tokenized or parsed.
 * Position is a 0-based index into the original pattern string.
 */
public class RegexSyntaxException extends RuntimeException {
    private final int position;

    public RegexSyntaxException(String message, int position) {
        super(message + " (position " + position + ")");
        this.position = position;
    }

    public RegexSyntaxException(String message) {
        super(message);
        this.position = 0;
    }

    public int getPosition() {
        return position;
    }
}

import java.util.Scanner;

/**
 * All keyboard input goes through here, so invalid typing (letters instead
 * of numbers, blank lines, ...) is handled in one place and never crashes the program.
 * If the input stream ends (Ctrl+Z / piped input), Scanner throws
 * NoSuchElementException which Main catches to exit politely.
 */
public final class InputHelper {

    private static final Scanner SCANNER = new Scanner(System.in);

    /**
     * Demo / documentation mode: when the environment variable ECHO_INPUT is set, lines that arrive
     * through a pipe are printed after the prompt, so a recorded session reads like a real terminal.
     * Passwords are shown as ******** in this mode. Normal use is not affected.
     */
    private static final boolean ECHO = System.getenv("ECHO_INPUT") != null;

    private InputHelper() { }

    /** Reads a line (may be empty). */
    public static String readLine(String prompt) {
        return read(prompt, true);
    }

    private static String read(String prompt, boolean visible) {
        System.out.print(prompt);
        String line = SCANNER.nextLine().trim();
        if (ECHO) {
            System.out.println(visible ? line : "********");
        }
        return line;
    }

    /** Keeps asking until the user types something. */
    public static String readRequired(String prompt) {
        while (true) {
            String s = readLine(prompt);
            if (!s.isEmpty()) {
                return s;
            }
            System.out.println("  [!] This field cannot be empty.");
        }
    }

    /** Keeps asking until a whole number is typed. */
    public static int readInt(String prompt) {
        while (true) {
            String s = readLine(prompt);
            try {
                return Integer.parseInt(s);
            } catch (NumberFormatException e) {
                System.out.println("  [!] Please enter a valid whole number.");
            }
        }
    }

    /** Whole number, or the default when the user just presses Enter. */
    public static int readIntOrDefault(String prompt, int defaultValue) {
        while (true) {
            String s = readLine(prompt);
            if (s.isEmpty()) {
                return defaultValue;
            }
            try {
                return Integer.parseInt(s);
            } catch (NumberFormatException e) {
                System.out.println("  [!] Please enter a valid whole number.");
            }
        }
    }

    /** Keeps asking until a rating from 1 to 10 is typed. */
    public static double readRating(String prompt) {
        while (true) {
            String s = readLine(prompt);
            try {
                double r = Double.parseDouble(s);
                if (r >= 1 && r <= 10) {
                    return r;
                }
                System.out.println("  [!] Rating must be between 1 and 10.");
            } catch (NumberFormatException e) {
                System.out.println("  [!] Please enter a number such as 8 or 7.5.");
            }
        }
    }

    public static boolean confirm(String prompt) {
        String s = readLine(prompt + " (y/n): ").toLowerCase();
        return s.equals("y") || s.equals("yes");
    }

    /** Hides typing when run from a real console; falls back to plain input otherwise. */
    public static String readPassword(String prompt) {
        java.io.Console console = System.console();
        if (console != null) {
            char[] chars = console.readPassword(prompt);
            if (chars == null) {
                throw new java.util.NoSuchElementException("input closed");
            }
            return new String(chars);
        }
        return read(prompt, false);      // not hidden by a console here, so mask it in demo mode
    }
}

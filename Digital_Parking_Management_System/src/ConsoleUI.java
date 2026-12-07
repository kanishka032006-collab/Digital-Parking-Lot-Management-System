import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Scanner;

/** Console input with validation, plus headings, messages and aligned tables. */
public class ConsoleUI {

    /** The user typed :q to abandon the current operation. */
    public static class CancelledException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    /** Input stream ended (Ctrl+Z / Ctrl+C or end of a piped file). */
    public static class InputClosedException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    private static final int WIDTH = 72;
    private static final int MAX_CELL = 30;
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT);

    private final Scanner in = new Scanner(System.in);
    private final boolean echo = Boolean.getBoolean("parking.echo");   // for recording sample sessions

    // ---------------------------------------------------------------- output

    private static String repeat(char c, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(c);
        }
        return sb.toString();
    }

    public void heading(String title) {
        System.out.println();
        System.out.println(repeat('=', WIDTH));
        System.out.println(repeat(' ', Math.max(0, (WIDTH - title.length()) / 2)) + title);
        System.out.println(repeat('=', WIDTH));
    }

    public void separator() {
        System.out.println(repeat('-', WIDTH));
    }

    public void line(String text) {
        System.out.println(text);
    }

    public void field(String label, Object value) {
        System.out.printf("  %-18s: %s%n", label, value);
    }

    public void success(String message) {
        System.out.println("[OK] " + message);
    }

    public void error(String message) {
        System.out.println("[ERROR] " + message);
    }

    public void info(String message) {
        System.out.println("[INFO] " + message);
    }

    public void table(String[] headers, List<String[]> rows) {
        if (rows.isEmpty()) {
            info("No records found.");
            return;
        }
        int[] widths = new int[headers.length];
        for (int i = 0; i < headers.length; i++) {
            widths[i] = headers[i].length();
            for (String[] row : rows) {
                widths[i] = Math.max(widths[i], Math.min(MAX_CELL, row[i].length()));
            }
        }
        StringBuilder border = new StringBuilder("+");
        for (int w : widths) {
            border.append(repeat('-', w + 2)).append('+');
        }
        System.out.println(border);
        printRow(headers, widths);
        System.out.println(border);
        for (String[] row : rows) {
            printRow(row, widths);
        }
        System.out.println(border);
        System.out.println(rows.size() + " record(s).");
    }

    private void printRow(String[] cells, int[] widths) {
        StringBuilder sb = new StringBuilder("|");
        for (int i = 0; i < cells.length; i++) {
            String cell = cells[i];
            if (cell.length() > widths[i]) {
                cell = cell.substring(0, widths[i] - 2) + "..";
            }
            sb.append(' ').append(String.format("%-" + widths[i] + "s", cell)).append(" |");
        }
        System.out.println(sb);
    }

    public static String money(long paise) {
        return "Rs. " + BigDecimal.valueOf(paise, 2).toPlainString();
    }

    // ---------------------------------------------------------------- input

    private String readLine(String prompt) {
        System.out.print(prompt + ": ");
        System.out.flush();
        String line;
        try {
            line = in.nextLine().trim();
        } catch (NoSuchElementException | IllegalStateException e) {
            throw new InputClosedException();
        }
        if (echo) {
            System.out.println(line);
        }
        return line;
    }

    private String readValue(String prompt) {
        String line = readLine(prompt);
        if (line.equalsIgnoreCase(":q")) {
            throw new CancelledException();
        }
        return line;
    }

    public int menu(String title, String backLabel, String... options) {
        heading(title);
        for (int i = 0; i < options.length; i++) {
            System.out.printf("  %d. %s%n", i + 1, options[i]);
        }
        System.out.println("  0. " + backLabel);
        separator();
        while (true) {
            String text = readLine("Enter choice");
            if (text.matches("[0-9]{1,2}") && Integer.parseInt(text) <= options.length) {
                return Integer.parseInt(text);
            }
            error("Please enter a number from 0 to " + options.length + ".");
        }
    }

    public int readId(String prompt) {
        while (true) {
            String text = readValue(prompt);
            if (text.matches("[0-9]{1,9}") && Integer.parseInt(text) > 0) {
                return Integer.parseInt(text);
            }
            error("ID must be a positive whole number.");
        }
    }

    public String readText(String prompt, int maxLength) {
        return readMatching(prompt, null, ".{1," + maxLength + "}",
                "This field is required (maximum " + maxLength + " characters).");
    }

    /**
     * Reads text that must match a pattern. If current is not null (an update),
     * pressing Enter keeps the current value.
     */
    public String readMatching(String prompt, String current, String regex, String help) {
        String label = current == null ? prompt : prompt + " [" + current + "]";
        while (true) {
            String text = readValue(label);
            if (text.isEmpty() && current != null) {
                return current;
            }
            boolean hasControl = text.chars().anyMatch(Character::isISOControl);
            if (!hasControl && text.matches(regex)) {
                return text;
            }
            error(help);
        }
    }

    /** Reads an amount of zero or more. If currentPaise is not null, Enter keeps it. */
    public long readMoney(String prompt, Long currentPaise) {
        String label = currentPaise == null ? prompt : prompt + " [" + BigDecimal.valueOf(currentPaise, 2) + "]";
        while (true) {
            String text = readValue(label);
            if (text.isEmpty() && currentPaise != null) {
                return currentPaise;
            }
            if (text.matches("[0-9]{1,5}(\\.[0-9]{1,2})?")) {
                return new BigDecimal(text).movePointRight(2).longValueExact();
            }
            error("Enter an amount from 0 to 99999.99 (digits only, no minus sign).");
        }
    }

    /** If defaultDate is not null, pressing Enter selects it. */
    public LocalDate readDate(String prompt, LocalDate defaultDate) {
        String label = prompt + " (yyyy-mm-dd)" + (defaultDate == null ? "" : " [" + defaultDate + "]");
        while (true) {
            String text = readValue(label);
            if (text.isEmpty() && defaultDate != null) {
                return defaultDate;
            }
            if (text.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                try {
                    return LocalDate.parse(text, DATE);
                } catch (DateTimeParseException e) {
                    // fall through to the message below
                }
            }
            error("Invalid date. Use a real date such as " + LocalDate.now() + ".");
        }
    }

    public LocalDateTime readDateTime(String prompt) {
        while (true) {
            String text = readValue(prompt + " (yyyy-mm-dd HH:mm)");
            if (text.matches("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}")) {
                try {
                    return LocalDateTime.parse(text, DATE_TIME);
                } catch (DateTimeParseException e) {
                    // fall through to the message below
                }
            }
            error("Invalid date and time. Use 24-hour form such as " + LocalDate.now() + " 18:30.");
        }
    }

    public YearMonth readMonth(String prompt, YearMonth defaultMonth) {
        while (true) {
            String text = readValue(prompt + " (yyyy-mm) [" + defaultMonth + "]");
            if (text.isEmpty()) {
                return defaultMonth;
            }
            if (text.matches("[0-9]{4}-(0[1-9]|1[0-2])")) {
                return YearMonth.parse(text);
            }
            error("Invalid month. Use a form such as " + defaultMonth + ".");
        }
    }

    /** Offers CAR, BIKE and VAN. If current is not null, Enter keeps it. */
    public String readType(String current) {
        line("  1. CAR   2. BIKE   3. VAN");
        String choice = readMatching("Vehicle type (1-3)",
                current == null ? null : String.valueOf(current.equals("CAR") ? 1 : current.equals("BIKE") ? 2 : 3),
                "[123]", "Please type 1, 2 or 3.");
        return choice.equals("1") ? "CAR" : choice.equals("2") ? "BIKE" : "VAN";
    }

    public boolean confirm(String question) {
        while (true) {
            String text = readValue(question + " (y/n)");
            if (text.equalsIgnoreCase("y")) {
                return true;
            }
            if (text.equalsIgnoreCase("n")) {
                return false;
            }
            error("Please type y or n.");
        }
    }
}

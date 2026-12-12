import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class Main extends Frame {
    private static final String DB_URL =
        "jdbc:mysql://localhost:3306/city_temperature_analysis";
    private static final String DB_USER = "root";
    private static final String DB_PASSWORD =
        System.getenv().getOrDefault("MYSQL_PASSWORD", "");

    private final TextField cityField = new TextField("Kolkata", 16);
    private final TextField dateField = new TextField("2026-07-05", 12);
    private final TextField minField = new TextField("27.0", 10);
    private final TextField maxField = new TextField("34.0", 10);
    private final TextField humidityField = new TextField("80", 10);
    private final TextArea output =
        new TextArea("", 18, 90, TextArea.SCROLLBARS_VERTICAL_ONLY);

    public Main() {
        super("City Temperature SQL Analysis System");
        setLayout(new BorderLayout(8, 8));
        setBackground(new Color(238, 242, 247));

        Panel form = new Panel(new GridLayout(0, 4, 8, 8));
        form.setBackground(new Color(238, 242, 247));
        addField(form, "City", cityField);
        addField(form, "Observation date (YYYY-MM-DD)", dateField);
        addField(form, "Minimum temperature (C)", minField);
        addField(form, "Maximum temperature (C)", maxField);
        addField(form, "Humidity (%)", humidityField);

        Panel buttons = new Panel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        buttons.setBackground(new Color(238, 242, 247));
        addButton(buttons, "Save Record", e -> saveRecord());
        addButton(buttons, "View All", e -> viewAll());
        addButton(buttons, "Highest Maximum", e -> highestMaximum());
        addButton(buttons, "Lowest Minimum", e -> lowestMinimum());
        addButton(buttons, "City Summary", e -> citySummary());
        addButton(buttons, "Monthly Average", e -> monthlyAverage());
        addButton(buttons, "Import CSV", e -> importCsv());
        addButton(buttons, "Clear", e -> output.setText(""));

        Panel top = new Panel(new BorderLayout());
        top.add(form, BorderLayout.CENTER);
        top.add(buttons, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        output.setFont(new Font("Consolas", Font.PLAIN, 13));
        add(output, BorderLayout.CENTER);
        setSize(1150, 700);
        setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) {
                dispose();
            }
        });
        setVisible(true);
        output.setText(
            "City Temperature SQL Analysis\n"
            + "Run sql/schema.sql, enter a record, or import the dataset CSV.");
    }

    private void addField(Panel panel, String label, TextField field) {
        panel.add(new Label(label));
        panel.add(field);
    }

    private void addButton(Panel panel, String label, ActionListener action) {
        Button button = new Button(label);
        button.addActionListener(action);
        panel.add(button);
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
    }

    private void saveRecord() {
        String sql = "INSERT INTO city_temperature "
            + "(city, observation_date, min_temp_c, max_temp_c, humidity_percent) "
            + "VALUES (?, ?, ?, ?, ?)";
        try {
            String city = cityField.getText().trim();
            LocalDate date = LocalDate.parse(dateField.getText().trim());
            double minimum = Double.parseDouble(minField.getText().trim());
            double maximum = Double.parseDouble(maxField.getText().trim());
            double humidity = Double.parseDouble(humidityField.getText().trim());

            if (city.isEmpty()) {
                showMessage("City cannot be empty.");
                return;
            }
            if (minimum > maximum) {
                showMessage("Minimum temperature cannot exceed maximum temperature.");
                return;
            }
            if (humidity < 0 || humidity > 100) {
                showMessage("Humidity must be between 0 and 100.");
                return;
            }

            try (Connection con = connect();
                 PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, city);
                ps.setDate(2, Date.valueOf(date));
                ps.setDouble(3, minimum);
                ps.setDouble(4, maximum);
                ps.setDouble(5, humidity);
                ps.executeUpdate();
            }
            output.setText("Record saved successfully.\nCity: " + city
                + "\nDate: " + date + "\nRange: " + minimum + " to "
                + maximum + " C\nHumidity: " + humidity + "%");
        } catch (DateTimeParseException ex) {
            showMessage("Date must use YYYY-MM-DD format.");
        } catch (NumberFormatException ex) {
            showMessage("Temperature and humidity must be valid numbers.");
        } catch (SQLException ex) {
            showMessage("Database error: " + ex.getMessage()
                + "\nRun sql/schema.sql and check the MySQL password.");
        }
    }

    private void viewAll() {
        runQuery(
            "SELECT temperature_id, city, observation_date, min_temp_c, "
            + "max_temp_c, humidity_percent "
            + "FROM city_temperature ORDER BY observation_date, city",
            "ALL CITY TEMPERATURE RECORDS");
    }

    private void highestMaximum() {
        runQuery(
            "SELECT city, observation_date, max_temp_c, humidity_percent "
            + "FROM city_temperature "
            + "ORDER BY max_temp_c DESC LIMIT 10",
            "HIGHEST MAXIMUM TEMPERATURES");
    }

    private void lowestMinimum() {
        runQuery(
            "SELECT city, observation_date, min_temp_c, humidity_percent "
            + "FROM city_temperature "
            + "ORDER BY min_temp_c ASC LIMIT 10",
            "LOWEST MINIMUM TEMPERATURES");
    }

    private void citySummary() {
        runQuery(
            "SELECT city, COUNT(*) AS observations, "
            + "AVG(min_temp_c) AS avg_min_c, AVG(max_temp_c) AS avg_max_c, "
            + "MIN(min_temp_c) AS lowest_min_c, "
            + "MAX(max_temp_c) AS highest_max_c, "
            + "AVG(humidity_percent) AS avg_humidity "
            + "FROM city_temperature GROUP BY city "
            + "ORDER BY avg_max_c DESC",
            "CITY TEMPERATURE SUMMARY");
    }

    private void monthlyAverage() {
        runQuery(
            "SELECT DATE_FORMAT(observation_date, '%Y-%m') AS month, "
            + "AVG(min_temp_c) AS avg_min_c, AVG(max_temp_c) AS avg_max_c, "
            + "AVG(humidity_percent) AS avg_humidity "
            + "FROM city_temperature GROUP BY month ORDER BY month",
            "MONTHLY TEMPERATURE AVERAGES");
    }

    private void runQuery(String sql, String heading) {
        StringBuilder result =
            new StringBuilder(heading + "\n" + "-".repeat(95) + "\n");
        try (Connection con = connect();
             Statement statement = con.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {
            ResultSetMetaData metadata = rs.getMetaData();
            int columns = metadata.getColumnCount();
            for (int i = 1; i <= columns; i++) {
                result.append(String.format("%-22s",
                    metadata.getColumnLabel(i)));
            }
            result.append("\n").append("-".repeat(110)).append("\n");

            boolean found = false;
            while (rs.next()) {
                found = true;
                for (int i = 1; i <= columns; i++) {
                    Object value = rs.getObject(i);
                    String text = value == null ? "NULL" : value.toString();
                    if (text.length() > 20) text = text.substring(0, 20);
                    result.append(String.format("%-22s", text));
                }
                result.append("\n");
            }
            if (!found) result.append("No records found.\n");
            output.setText(result.toString());
        } catch (SQLException ex) {
            showMessage("Database error: " + ex.getMessage());
        }
    }

    private void importCsv() {
        FileDialog chooser =
            new FileDialog(this, "Select City Temperature CSV", FileDialog.LOAD);
        chooser.setFile("*.csv");
        chooser.setVisible(true);

        if (chooser.getDirectory() == null || chooser.getFile() == null) return;
        File csvFile = new File(chooser.getDirectory(), chooser.getFile());
        String insertSql = "INSERT INTO city_temperature "
            + "(city, observation_date, min_temp_c, max_temp_c, humidity_percent) "
            + "VALUES (?, ?, ?, ?, ?) "
            + "ON DUPLICATE KEY UPDATE min_temp_c = VALUES(min_temp_c), "
            + "max_temp_c = VALUES(max_temp_c), "
            + "humidity_percent = VALUES(humidity_percent)";

        int imported = 0;
        try (BufferedReader reader = new BufferedReader(
                 new InputStreamReader(
                     new FileInputStream(csvFile), StandardCharsets.UTF_8));
             Connection con = connect()) {
            String headerLine = reader.readLine();
            if (headerLine == null) {
                throw new IllegalArgumentException("The CSV file is empty.");
            }

            List<String> headers = parseCsvLine(headerLine);
            Map<String, Integer> columns = new HashMap<>();
            for (int i = 0; i < headers.size(); i++) {
                columns.put(normalizeHeader(headers.get(i)), i);
            }

            Integer cityIndex =
                findColumn(columns, "city");
            Integer dateIndex =
                findColumn(columns, "observation_date", "date");
            Integer minIndex =
                findColumn(columns, "min_temp_c", "minimum_temperature");
            Integer maxIndex =
                findColumn(columns, "max_temp_c", "maximum_temperature");
            Integer humidityIndex =
                findColumn(columns, "humidity_percent", "humidity");

            if (cityIndex == null || dateIndex == null
                || minIndex == null || maxIndex == null
                || humidityIndex == null) {
                throw new IllegalArgumentException(
                    "CSV requires city, observation_date, min_temp_c, "
                    + "max_temp_c, and humidity_percent columns.");
            }

            con.setAutoCommit(false);
            try (PreparedStatement ps = con.prepareStatement(insertSql)) {
                String line;
                int lineNumber = 1;
                while ((line = reader.readLine()) != null) {
                    lineNumber++;
                    if (line.trim().isEmpty()) continue;
                    List<String> values = parseCsvLine(line);
                    String city = getValue(values, cityIndex).trim();
                    String dateText = getValue(values, dateIndex).trim();
                    double minimum =
                        Double.parseDouble(getValue(values, minIndex).trim());
                    double maximum =
                        Double.parseDouble(getValue(values, maxIndex).trim());
                    double humidity =
                        Double.parseDouble(getValue(values, humidityIndex).trim());

                    if (city.isEmpty()) {
                        throw new IllegalArgumentException(
                            "Missing city on line " + lineNumber);
                    }
                    if (minimum > maximum) {
                        throw new IllegalArgumentException(
                            "Minimum exceeds maximum on line " + lineNumber);
                    }
                    if (humidity < 0 || humidity > 100) {
                        throw new IllegalArgumentException(
                            "Humidity out of range on line " + lineNumber);
                    }

                    ps.setString(1, city);
                    ps.setDate(2, Date.valueOf(LocalDate.parse(dateText)));
                    ps.setDouble(3, minimum);
                    ps.setDouble(4, maximum);
                    ps.setDouble(5, humidity);
                    ps.addBatch();
                    imported++;
                }
                ps.executeBatch();
                con.commit();
            } catch (Exception ex) {
                con.rollback();
                throw ex;
            }

            output.setText("CSV import completed.\n"
                + imported + " records inserted or updated.");
        } catch (IllegalArgumentException ex) {
            showMessage("CSV error: " + ex.getMessage());
        } catch (SQLException ex) {
            showMessage("Database error: " + ex.getMessage());
        } catch (IOException ex) {
            showMessage("Could not read the CSV file: " + ex.getMessage());
        }
    }

    private static String normalizeHeader(String header) {
        return header.trim().toLowerCase(Locale.ROOT)
            .replace("-", "_").replace(" ", "_");
    }

    private static Integer findColumn(
        Map<String, Integer> columns, String... names) {
        for (String name : names) {
            Integer index = columns.get(normalizeHeader(name));
            if (index != null) return index;
        }
        return null;
    }

    private static String getValue(List<String> values, int index) {
        return index >= values.size() ? "" : values.get(index);
    }

    private static List<String> parseCsvLine(String line) {
        List<String> values = new ArrayList<>();
        StringBuilder value = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < line.length()
                    && line.charAt(i + 1) == '"') {
                    value.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == ',' && !quoted) {
                values.add(value.toString());
                value.setLength(0);
            } else {
                value.append(c);
            }
        }
        values.add(value.toString());
        return values;
    }

    private void showMessage(String message) {
        output.setText(message);
    }

    public static void main(String[] args) {
        EventQueue.invokeLater(Main::new);
    }
}

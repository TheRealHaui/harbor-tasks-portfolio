package org.timetracker.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.ZoneId;

@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String dataDir = "./data";
    private String dbFile = "timetracker.db";
    private String timeZone = "Europe/Vienna";
    private boolean demoData = false;
    private final Bootstrap bootstrap = new Bootstrap();
    private final Analysis analysis = new Analysis();
    private final Export export = new Export();
    private final Import imports = new Import();

    public ZoneId zoneId() {
        return ZoneId.of(timeZone);
    }

    public String getDataDir() { return dataDir; }
    public void setDataDir(String dataDir) { this.dataDir = dataDir; }
    public String getDbFile() { return dbFile; }
    public void setDbFile(String dbFile) { this.dbFile = dbFile; }
    public String getTimeZone() { return timeZone; }
    public void setTimeZone(String timeZone) { this.timeZone = timeZone; }
    public boolean isDemoData() { return demoData; }
    public void setDemoData(boolean demoData) { this.demoData = demoData; }
    public Bootstrap getBootstrap() { return bootstrap; }
    public Analysis getAnalysis() { return analysis; }
    public Export getExport() { return export; }
    // "import" is a keyword, hence the odd name
    public Import getImport() { return imports; }

    public static class Bootstrap {
        private String adminPassword = "";
        public String getAdminPassword() { return adminPassword; }
        public void setAdminPassword(String adminPassword) { this.adminPassword = adminPassword; }
    }

    public static class Analysis {
        private int previewLimit = 500;
        private int exportLimit = 100_000;
        public int getPreviewLimit() { return previewLimit; }
        public void setPreviewLimit(int previewLimit) { this.previewLimit = previewLimit; }
        public int getExportLimit() { return exportLimit; }
        public void setExportLimit(int exportLimit) { this.exportLimit = exportLimit; }
    }

    public static class Export {
        private String csvDelimiter = ",";
        public String getCsvDelimiter() { return csvDelimiter; }
        public void setCsvDelimiter(String csvDelimiter) { this.csvDelimiter = csvDelimiter; }
    }

    public static class Import {
        private int maxEntries = 5000;
        public int getMaxEntries() { return maxEntries; }
        public void setMaxEntries(int maxEntries) { this.maxEntries = maxEntries; }
    }
}

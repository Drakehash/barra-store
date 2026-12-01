package org.bukkit.configuration.file;
import java.util.*;
public class FileConfiguration {
    private final Map<String, Object> m;
    public FileConfiguration(Map<String, Object> m) { this.m = m; }
    public String getString(String k, String d) { Object v = m.get(k); return v == null ? d : String.valueOf(v); }
    public int getInt(String k, int d) { Object v = m.get(k); return v == null ? d : ((Number) v).intValue(); }
    public boolean getBoolean(String k, boolean d) { Object v = m.get(k); return v == null ? d : (Boolean) v; }
    @SuppressWarnings("unchecked") public List<String> getStringList(String k) { Object v = m.get(k); return v == null ? new ArrayList<>() : (List<String>) v; }
}

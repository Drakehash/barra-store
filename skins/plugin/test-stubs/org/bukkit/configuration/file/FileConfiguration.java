package org.bukkit.configuration.file;
import java.util.*;
public class FileConfiguration {
    private final Map<String, Object> m;
    public FileConfiguration(Map<String, Object> m) { this.m = m; }
    public String getString(String k, String d) { Object v = m.get(k); return v == null ? d : String.valueOf(v); }
    public boolean getBoolean(String k, boolean d) { Object v = m.get(k); return v == null ? d : (Boolean) v; }
}

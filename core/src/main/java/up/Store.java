package up;
/** Tiny notebook that survives a crash. */
public interface Store { String get(String k); void put(String k, String v); }

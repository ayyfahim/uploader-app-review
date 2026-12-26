package up;
/** A problem that trying again will not fix (bad job, refused by YouTube...). */
public class Fatal extends Exception { public Fatal(String m) { super(m); } }

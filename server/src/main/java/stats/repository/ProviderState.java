package stats.repository;

/** The state parameter: prodaccepted, testaccepted or (anything else) all */
public enum ProviderState {
    ALL(null, ""),
    PRODACCEPTED("prodaccepted", "_pa"),
    TESTACCEPTED("testaccepted", "_ta");

    private final String value;
    private final String columnSuffix;

    ProviderState(String value, String columnSuffix) {
        this.value = value;
        this.columnSuffix = columnSuffix;
    }

    /** The value in the state column of the logins, null for all */
    public String value() {
        return value;
    }

    /** The suffix of the count columns of the continuous aggregates */
    public String columnSuffix() {
        return columnSuffix;
    }

    public static ProviderState of(String state) {
        if (PRODACCEPTED.value.equals(state)) {
            return PRODACCEPTED;
        }
        if (TESTACCEPTED.value.equals(state)) {
            return TESTACCEPTED;
        }
        return ALL;
    }
}

package stats.repository;

import stats.time.Scale;

import java.util.List;

/** The groupings of the continuous aggregates, see the migration V2__continuous_aggregates.sql */
public enum Grouping {
    SP_IDP("sp_idp", List.of(Grouping.SP_ENTITY_ID, Grouping.IDP_ENTITY_ID)),
    SP("sp", List.of(Grouping.SP_ENTITY_ID)),
    IDP("idp", List.of(Grouping.IDP_ENTITY_ID)),
    TOTAL("total", List.of());

    public static final String SP_ENTITY_ID = "sp_entity_id";
    public static final String IDP_ENTITY_ID = "idp_entity_id";

    private final String prefix;
    private final List<String> columns;

    Grouping(String prefix, List<String> columns) {
        this.prefix = prefix;
        this.columns = columns;
    }

    public List<String> columns() {
        return columns;
    }

    /** The name of the continuous aggregate, server owned so safe to use in SQL */
    public String view(Scale scale) {
        if (!scale.aggregated()) {
            throw new IllegalArgumentException("No continuous aggregate for " + scale);
        }
        return prefix + "_users_" + scale.lowerCase();
    }

    public static Grouping of(boolean sp, boolean idp) {
        return sp && idp ? SP_IDP : sp ? SP : idp ? IDP : TOTAL;
    }
}

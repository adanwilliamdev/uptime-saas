package db.migration;

import java.sql.Statement;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/** Índice por data para a limpeza de logs antigos (retenção) sem varrer a tabela inteira. */
public class V2__Ping_logs_created_at_index extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws Exception {
        try (Statement st = context.getConnection().createStatement()) {
            st.execute("CREATE INDEX ix_ping_logs_created_at ON ping_logs (created_at)");
        }
    }
}

package club.dnd5.portal.config.liquibase;

import liquibase.Scope;
import liquibase.change.custom.CustomTaskChange;
import liquibase.database.Database;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.CustomChangeException;
import liquibase.exception.ValidationErrors;
import liquibase.logging.Logger;
import liquibase.resource.ResourceAccessor;
import lombok.Getter;
import lombok.Setter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.Objects;

/**
 * Заливка механики листа персонажа из JSON-файла партии ({@code db/changelog/data/mechanics/*.json}).
 *
 * <p>Файл — {@code {"records": [{"table", "id", "name", "mechanics"?, "activeEffects"?, "damage"?, "startingEquipment"?}]}}.
 * Формат и правила проверки — {@link MechanicsData}; содержимое проверяет {@code MechanicsDataTest}
 * до того, как партия попадёт в базу.</p>
 *
 * <p>Правки, уже сделанные в мастерской, не затираются:</p>
 * <ul>
 * <li>{@code mechanics} сливается с текущей глубоко, и при совпадении ключа побеждает то, что уже в базе
 * (так к спасброскам класса из 0045 добавляются владения, а не заменяют их);</li>
 * <li>{@code previous} — значения прежней партии, которые эта заменяет: совпавшие с базой убираются
 * перед слиянием, изменённые в мастерской остаются;</li>
 * <li>{@code active_effects}, {@code damage} и {@code starting_equipment} пишутся, только если в базе их ещё нет.</li>
 * </ul>
 *
 * <p>Запись сверяется по id И названию: на стенде, где id разошлись или запись переименована,
 * она пропускается с предупреждением в журнале, а не роняет запуск приложения.</p>
 */
@Getter
@Setter
public class MechanicsDataChange implements CustomTaskChange {
	private static final ObjectMapper JSON = new ObjectMapper();

	/** Путь файла партии в classpath. */
	private String file;

	/** {@code "true"} — откат партии с {@code previous}: новые значения заменяются прежними. */
	private String reverse;

	private ResourceAccessor resourceAccessor;
	private int records;
	private int updated;
	private int skipped;

	@Override
	public void execute(Database database) throws CustomChangeException {
		Connection connection = ((JdbcConnection) database.getConnection()).getUnderlyingConnection();
		Logger log = Scope.getCurrentScope().getLog(getClass());
		JsonNode root = read();
		try {
			for (JsonNode record : root.path("records")) {
				records++;
				String table = record.path("table").asString();
				int id = record.path("id").asInt();
				String name = record.path("name").asString();
				if (apply(connection, table, id, name,
					Boolean.parseBoolean(reverse) ? MechanicsData.reversed(record) : record)) {
					updated++;
				} else {
					skipped++;
					log.warning(String.format("%s: %s #%d «%s» не найдена или переименована — пропущена", file, table, id, name));
				}
			}
		} catch (SQLException e) {
			throw new CustomChangeException("Партия механики " + file + " не залита", e);
		}
	}

	private JsonNode read() throws CustomChangeException {
		// партия лежит в classpath; ResourceAccessor Liquibase — если он уже передан
		try (InputStream in = resourceAccessor != null
			? resourceAccessor.getExisting(file).openInputStream()
			: Objects.requireNonNull(getClass().getClassLoader().getResourceAsStream(file), file)) {
			return JSON.readTree(in);
		} catch (IOException | NullPointerException e) {
			throw new CustomChangeException("Не прочитан файл " + file, e);
		}
	}

	private boolean apply(Connection connection, String table, int id, String name, JsonNode record) throws SQLException {
		MechanicsData.Target target = MechanicsData.TARGETS.get(table);
		String select = "SELECT name, " + String.join(", ", target.columns()) + " FROM " + table + " WHERE id = ? FOR UPDATE";
		Map<String, String> current = new java.util.HashMap<>();
		try (PreparedStatement ps = connection.prepareStatement(select)) {
			ps.setInt(1, id);
			try (ResultSet rs = ps.executeQuery()) {
				if (!rs.next() || !Objects.equals(MechanicsData.normalizeName(rs.getString(1)), MechanicsData.normalizeName(name))) {
					return false;
				}
				for (String column : target.columns()) {
					current.put(column, rs.getString(column));
				}
			}
		}

		Map<String, String> next = MechanicsData.plan(target, current, record);
		if (next.isEmpty()) {
			return true;
		}

		StringBuilder update = new StringBuilder("UPDATE ").append(table).append(" SET ");
		int index = 0;
		for (String column : next.keySet()) {
			update.append(index++ == 0 ? "" : ", ").append(column).append(" = CAST(? AS jsonb)");
		}
		update.append(" WHERE id = ?");
		try (PreparedStatement ps = connection.prepareStatement(update.toString())) {
			int parameter = 1;
			for (String value : next.values()) {
				ps.setString(parameter++, value);
			}
			ps.setInt(parameter, id);
			ps.executeUpdate();
		}
		return true;
	}

	@Override
	public String getConfirmationMessage() {
		return file + ": записей " + records + ", обработано " + updated + ", пропущено " + skipped;
	}

	@Override
	public void setUp() {
		// параметры задаются сеттерами из changelog
	}

	@Override
	public void setFileOpener(ResourceAccessor resourceAccessor) {
		this.resourceAccessor = resourceAccessor;
	}

	@Override
	public ValidationErrors validate(Database database) {
		ValidationErrors errors = new ValidationErrors();
		if (file == null || file.isBlank()) {
			errors.addError("MechanicsDataChange: не задан file");
			return errors;
		}
		try {
			for (String problem : MechanicsData.validate(read())) {
				errors.addError(file + ": " + problem);
			}
		} catch (CustomChangeException e) {
			errors.addError(e.getMessage());
		}
		return errors;
	}
}

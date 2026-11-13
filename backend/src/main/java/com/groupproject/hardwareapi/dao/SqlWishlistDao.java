package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.WishlistRow;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * PostgreSQL implementation of {@link WishlistDao}. Every statement filters on user_id, so a guessed ID reaches
 * nothing.
 */
@Repository
@Profile("!in-memory")
public class SqlWishlistDao implements WishlistDao {

    private static final String COLUMNS = "SELECT item_id, part_id, note, added_at FROM app.wishlist_item ";

    private static final String ITEMS = COLUMNS + "WHERE user_id = :userId ORDER BY added_at DESC, item_id DESC";

    private static final String ITEM = COLUMNS + "WHERE user_id = :userId AND item_id = :id";

    private static final String ITEM_FOR_PART = COLUMNS + "WHERE user_id = :userId AND part_id = CAST(:partId AS uuid)";

    private static final String INSERT = """
            INSERT INTO app.wishlist_item (user_id, part_id, note) VALUES (:userId, CAST(:partId AS uuid), :note)
            RETURNING item_id, part_id, note, added_at
            """;

    private static final String UPDATE_NOTE =
            "UPDATE app.wishlist_item SET note = :note WHERE user_id = :userId AND item_id = :id";

    private static final String DELETE = "DELETE FROM app.wishlist_item WHERE user_id = :userId AND item_id = :id";

    private static final RowMapper<WishlistRow> ROW = (rs, n) -> new WishlistRow(rs.getLong("item_id"),
            rs.getString("part_id"), rs.getString("note"), rs.getObject("added_at", OffsetDateTime.class));

    private final NamedParameterJdbcTemplate jdbc;

    public SqlWishlistDao(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static MapSqlParameterSource params(long userId) {
        return new MapSqlParameterSource("userId", userId);
    }

    @Override
    public List<WishlistRow> findItems(long userId) {
        return jdbc.query(ITEMS, params(userId), ROW);
    }

    @Override
    public Optional<WishlistRow> findItem(long userId, long itemId) {
        return jdbc.query(ITEM, params(userId).addValue("id", itemId), ROW).stream().findFirst();
    }

    @Override
    public Optional<WishlistRow> findItemForPart(long userId, String partId) {
        return jdbc.query(ITEM_FOR_PART, params(userId).addValue("partId", partId), ROW).stream().findFirst();
    }

    @Override
    public WishlistRow addItem(long userId, String partId, String note) {
        return jdbc.queryForObject(INSERT, params(userId).addValue("partId", partId).addValue("note", note), ROW);
    }

    @Override
    public boolean updateNote(long userId, long itemId, String note) {
        return jdbc.update(UPDATE_NOTE, params(userId).addValue("id", itemId).addValue("note", note)) == 1;
    }

    @Override
    public boolean removeItem(long userId, long itemId) {
        return jdbc.update(DELETE, params(userId).addValue("id", itemId)) == 1;
    }

    @Override
    public int deleteAllForUser(long userId) {
        return jdbc.update("DELETE FROM app.wishlist_item WHERE user_id = :userId", params(userId));
    }
}

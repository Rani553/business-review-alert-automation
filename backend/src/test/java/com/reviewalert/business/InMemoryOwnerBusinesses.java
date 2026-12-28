package com.reviewalert.business;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A fake {@link OwnerBusinesses} for the HTTP tests. It follows the same rules as the database
 * queries: a business is visible only to its owner and only while it is active or paused, and an
 * owner has each place once among those. The real queries are proven on PostgreSQL in CI.
 */
public final class InMemoryOwnerBusinesses implements OwnerBusinesses {

    private static final Set<String> VISIBLE = Set.of("active", "paused");

    private static final class Row {
        int id;
        Integer ownerId;
        String name;
        String placeId;
        String chatId;
        String status;
        Instant createdAt;
    }

    private final Map<Integer, Row> rows = new LinkedHashMap<>();
    private int nextId = 1;

    /** Adds a row behind the API's back, like SQL does. */
    public synchronized int seed(Integer ownerId, String name, String placeId, String chatId, String status) {
        Row row = new Row();
        row.id = nextId++;
        row.ownerId = ownerId;
        row.name = name;
        row.placeId = placeId;
        row.chatId = chatId;
        row.status = status;
        row.createdAt = Instant.parse("2026-12-28T10:00:00Z").plusSeconds(row.id);
        rows.put(row.id, row);
        return row.id;
    }

    /** What the Telegram link tests need to know about a row, whoever owns it. */
    public record Info(Integer ownerId, String name, String status) {
    }

    public synchronized Optional<Info> info(int id) {
        return Optional.ofNullable(rows.get(id)).map(r -> new Info(r.ownerId, r.name, r.status));
    }

    public synchronized String chatOf(int id) {
        return rows.get(id).chatId;
    }

    public synchronized void setChat(int id, String chatId) {
        rows.get(id).chatId = chatId;
    }

    public synchronized void setOwner(int id, int ownerId) {
        rows.get(id).ownerId = ownerId;
    }

    public synchronized String status(int id) {
        return rows.get(id).status;
    }

    public synchronized void setStatus(int id, String status) {
        rows.get(id).status = status;
    }

    @Override
    public synchronized BusinessResponse create(int ownerId, String placeId, String businessName) {
        if (rows.values().stream().anyMatch(r -> isVisibleTo(r, ownerId) && r.placeId.equals(placeId))) {
            throw new DuplicatePlaceException();
        }
        return toResponse(rows.get(seed(ownerId, businessName, placeId, null, "active")));
    }

    @Override
    public synchronized List<BusinessResponse> list(int ownerId) {
        List<Row> mine = new ArrayList<>(rows.values().stream().filter(r -> isVisibleTo(r, ownerId)).toList());
        mine.sort(Comparator.comparing((Row r) -> r.createdAt).thenComparing(r -> r.id).reversed());
        return mine.stream().map(InMemoryOwnerBusinesses::toResponse).toList();
    }

    @Override
    public synchronized Optional<BusinessResponse> find(int ownerId, int id) {
        return Optional.ofNullable(rows.get(id)).filter(r -> isVisibleTo(r, ownerId))
                .map(InMemoryOwnerBusinesses::toResponse);
    }

    @Override
    public synchronized Optional<BusinessResponse> updateStatus(int ownerId, int id, String status) {
        return Optional.ofNullable(rows.get(id)).filter(r -> isVisibleTo(r, ownerId)).map(row -> {
            row.status = status;
            return toResponse(row);
        });
    }

    private static boolean isVisibleTo(Row row, int ownerId) {
        return row.ownerId != null && row.ownerId == ownerId && VISIBLE.contains(row.status);
    }

    private static BusinessResponse toResponse(Row row) {
        return new BusinessResponse(row.id, row.name, row.placeId, row.status,
                row.chatId != null && !row.chatId.isBlank(), row.createdAt);
    }
}

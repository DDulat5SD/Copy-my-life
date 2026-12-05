package com.copymylife.copymylife.service;

import com.copymylife.copymylife.dto.AdminRewardViews;
import com.copymylife.copymylife.model.AdminRewardActionType;
import com.copymylife.copymylife.model.RewardAccount;
import com.copymylife.copymylife.model.RewardItem;
import com.copymylife.copymylife.model.RewardTransactionType;
import com.copymylife.copymylife.model.User;
import com.copymylife.copymylife.repository.RewardAccountRepository;
import com.copymylife.copymylife.repository.RewardTransactionRepository;
import com.copymylife.copymylife.repository.UserRepository;
import com.copymylife.copymylife.repository.UserRewardItemRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

// Admin Rewards Management, read side: analytics, member search, one member's Rewards and the
// ledger and audit lists. Read-only: nothing here settles, creates or changes anything, so looking
// at a member never changes their Rewards. Totals come from aggregate SQL and every list is one
// bounded page (LIMIT size + 1 tells whether there is more); no table is loaded whole.
@Service
public class AdminRewardQueries {

    static final int MAX_PAGE = 50;
    static final int RECENT = 10;
    static final int DAYS = 30;
    // Longest date range the lists answer.
    static final int MAX_RANGE_DAYS = 366;

    private final NamedParameterJdbcTemplate jdbc;
    private final RewardService rewardService;
    private final AdminRewardService adminRewardService;
    private final UserRepository userRepository;
    private final RewardAccountRepository accountRepository;
    private final RewardTransactionRepository transactionRepository;
    private final UserRewardItemRepository itemRepository;

    public AdminRewardQueries(
            NamedParameterJdbcTemplate jdbc,
            RewardService rewardService,
            AdminRewardService adminRewardService,
            UserRepository userRepository,
            RewardAccountRepository accountRepository,
            RewardTransactionRepository transactionRepository,
            UserRewardItemRepository itemRepository
    ) {
        this.jdbc = jdbc;
        this.rewardService = rewardService;
        this.adminRewardService = adminRewardService;
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.itemRepository = itemRepository;
    }

    public AdminRewardViews.Config config() {
        return new AdminRewardViews.Config(
                rewardService.isEnabled(),
                adminRewardService.grantsEnabled(),
                adminRewardService.maxPoints(),
                adminRewardService.maxXp(),
                AdminRewardService.REASON_MIN,
                AdminRewardService.REASON_MAX,
                StreakRules.MAX_FREEZES,
                RewardRules.LEVEL_XP,
                Arrays.stream(RewardItem.values())
                        .map(item -> new AdminRewardViews.CatalogItem(item.code(), item.getDisplayName(),
                                item.getCategory().name(), item.isConsumable(), item.getPrice(), item.getRequiredLevel()))
                        .toList());
    }

    // ---- overview ----

    @Transactional(readOnly = true)
    public AdminRewardViews.Overview overview() {
        MapSqlParameterSource none = new MapSqlParameterSource();
        AdminRewardViews.Totals totals = jdbc.queryForObject("""
                SELECT
                    COALESCE(SUM(t.points_delta) FILTER (WHERE t.points_delta > 0), 0) AS points_granted,
                    COALESCE(SUM(t.xp_delta) FILTER (WHERE t.xp_delta > 0), 0) AS xp_granted,
                    COALESCE(-SUM(t.points_delta) FILTER (WHERE t.type = 'PURCHASE'), 0) AS points_spent,
                    COUNT(*) FILTER (WHERE t.type = 'PURCHASE') AS purchases,
                    COUNT(*) FILTER (WHERE t.type = 'FREEZE_USED') AS freezes_used,
                    COALESCE(SUM(t.points_delta) FILTER (WHERE t.type = 'ADMIN_GRANT'), 0) AS admin_points,
                    COALESCE(SUM(t.xp_delta) FILTER (WHERE t.type = 'ADMIN_GRANT'), 0) AS admin_xp,
                    COALESCE(-SUM(t.points_delta) FILTER (WHERE t.type = 'ADMIN_CORRECTION'), 0) AS admin_points_back,
                    COALESCE(-SUM(t.xp_delta) FILTER (WHERE t.type = 'ADMIN_CORRECTION'), 0) AS admin_xp_back,
                    COUNT(*) FILTER (WHERE t.type = 'ADMIN_GIFT') AS admin_gifts,
                    COUNT(*) AS transactions,
                    (SELECT COUNT(DISTINCT r.user_id) FROM reward_transactions r
                     WHERE r.created_at >= now() - INTERVAL '30 days') AS active_accounts,
                    (SELECT COUNT(*) FROM reward_accounts) AS accounts,
                    (SELECT COUNT(*) FROM reward_accounts WHERE streak_current > 0) AS active_streaks,
                    (SELECT COALESCE(SUM(points_balance), 0) FROM reward_accounts) AS points_held
                FROM reward_transactions t
                """, none, (rs, row) -> new AdminRewardViews.Totals(
                rs.getLong("points_granted"), rs.getLong("xp_granted"), rs.getLong("points_spent"),
                rs.getLong("purchases"), rs.getLong("freezes_used"), rs.getLong("accounts"),
                rs.getLong("active_accounts"), rs.getLong("active_streaks"), rs.getLong("points_held"),
                rs.getLong("admin_points"), rs.getLong("admin_xp"), rs.getLong("admin_points_back"),
                rs.getLong("admin_xp_back"), rs.getLong("admin_gifts"), rs.getLong("transactions")));

        // The last DAYS reward days (each member's own local date), with empty days as zeros.
        List<AdminRewardViews.Day> daily = jdbc.query("""
                SELECT d.day::date AS day,
                       COALESCE(t.transactions, 0) AS transactions, COALESCE(t.earned, 0) AS earned,
                       COALESCE(t.spent, 0) AS spent, COALESCE(t.xp, 0) AS xp, COALESCE(t.members, 0) AS members
                FROM generate_series(CURRENT_DATE - CAST(:back AS integer), CURRENT_DATE, INTERVAL '1 day') AS d(day)
                LEFT JOIN (
                    SELECT local_date, COUNT(*) AS transactions,
                           SUM(points_delta) FILTER (WHERE points_delta > 0) AS earned,
                           -SUM(points_delta) FILTER (WHERE points_delta < 0) AS spent,
                           SUM(xp_delta) AS xp, COUNT(DISTINCT user_id) AS members
                    FROM reward_transactions
                    WHERE local_date >= CURRENT_DATE - CAST(:back AS integer)
                    GROUP BY local_date
                ) t ON t.local_date = d.day::date
                ORDER BY 1
                """, new MapSqlParameterSource("back", DAYS - 1), (rs, row) -> new AdminRewardViews.Day(
                rs.getObject("day", LocalDate.class), rs.getLong("transactions"), rs.getLong("earned"),
                rs.getLong("spent"), rs.getLong("xp"), rs.getLong("members")));

        return new AdminRewardViews.Overview(rewardService.isEnabled(), adminRewardService.grantsEnabled(), totals, daily,
                transactions(null, null, null, null, null, 0, RECENT).items(),
                actions(null, null, null, null, null, null, 0, RECENT).items());
    }

    // ---- members ----

    // By internal id (digits), or by part of the name, username or email. One page, by id.
    @Transactional(readOnly = true)
    public AdminRewardViews.Page<AdminRewardViews.Member> searchMembers(String query, int page, int size) {
        String q = query == null ? "" : query.strip();
        if (q.length() < 2 && !q.matches("\\d+")) {
            throw refused(HttpStatus.BAD_REQUEST, "Search with at least 2 characters, or a user id");
        }
        if (q.length() > 100) {
            throw refused(HttpStatus.BAD_REQUEST, "Search with at most 100 characters");
        }
        int number = Math.max(0, page);
        int length = clamp(size, 20);
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("pattern", "%" + likeEscape(q.toLowerCase()) + "%")
                .addValue("limit", length + 1)
                .addValue("offset", (long) number * length);
        String byId = "";
        if (q.matches("\\d{1,18}")) {
            byId = "u.id = :id OR ";
            params.addValue("id", Long.parseLong(q));
        }
        List<AdminRewardViews.Member> rows = jdbc.query("""
                SELECT u.id, u.name, u.username, u.email, u.role, u.banned,
                       a.user_id IS NOT NULL AS has_account, a.points_balance, a.xp_total
                FROM users u
                LEFT JOIN reward_accounts a ON a.user_id = u.id
                WHERE %s lower(coalesce(u.username, '')) LIKE :pattern ESCAPE '\\'
                   OR lower(u.email) LIKE :pattern ESCAPE '\\'
                   OR lower(coalesce(u.name, '')) LIKE :pattern ESCAPE '\\'
                ORDER BY u.id
                LIMIT :limit OFFSET :offset
                """.formatted(byId), params, MEMBER);
        return page(number, length, rows);
    }

    @Transactional(readOnly = true)
    public AdminRewardViews.MemberDetail member(Long userId) {
        User user = (userId == null ? Optional.<User>empty() : userRepository.findById(userId))
                .orElseThrow(() -> refused(HttpStatus.NOT_FOUND, "Member not found"));
        Optional<RewardAccount> found = accountRepository.findById(user.getId());
        AdminRewardViews.Account account = found.map(this::account).orElse(null);
        AdminRewardViews.Member member = new AdminRewardViews.Member(user.getId(), user.getName(), user.getUsername(),
                user.getEmail(), user.getRole(), user.isBanned(), found.isPresent(),
                found.map(RewardAccount::getPointsBalance).orElse(null), found.map(RewardAccount::getXpTotal).orElse(null),
                found.map(a -> RewardRules.level(a.getXpTotal()).level()).orElse(null));
        List<AdminRewardViews.OwnedItem> items = itemRepository.findByUserIdOrderByAcquiredAtAscIdAsc(user.getId()).stream()
                .map(mine -> {
                    Optional<RewardItem> item = RewardItem.fromCode(mine.getItemCode());
                    return new AdminRewardViews.OwnedItem(mine.getItemCode(),
                            item.map(RewardItem::getDisplayName).orElse(mine.getItemCode()), mine.getSlot(),
                            mine.isEquipped(), mine.getAcquiredAt(), item.isPresent());
                })
                .toList();
        return new AdminRewardViews.MemberDetail(member, account, items,
                transactions(user.getId(), null, null, null, null, 0, RECENT).items(),
                actions(null, user.getId(), null, null, null, null, 0, RECENT).items());
    }

    private AdminRewardViews.Account account(RewardAccount account) {
        RewardRules.Level level = RewardRules.level(account.getXpTotal());
        LocalDate today = LocalDate.ofInstant(Instant.now(), ZoneId.of(account.getTimeZone()));
        StreakRules.State streak = account.streakState();
        return new AdminRewardViews.Account(account.getPointsBalance(), account.getXpTotal(), level.level(),
                RewardRules.MAX_LEVEL, level.nextLevelXp(), level.xpForNextLevel(), streak.current(), streak.best(),
                streak.freezes(), account.getTimeZone(), today,
                transactionRepository.existsByUserIdAndTypeAndLocalDate(account.getUserId(), RewardTransactionType.CHECK_IN, today),
                account.getStreakStartedOn(), account.getStreakSettledThrough(), account.getCreatedAt());
    }

    // ---- ledger ----

    @Transactional(readOnly = true)
    public AdminRewardViews.Page<AdminRewardViews.Transaction> transactions(Long userId, String type, LocalDate from,
                                                                          LocalDate to, Long transactionId,
                                                                          int page, int size) {
        int number = Math.max(0, page);
        int length = clamp(size, 20);
        StringBuilder where = new StringBuilder("WHERE TRUE");
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("limit", length + 1).addValue("offset", (long) number * length);
        if (userId != null) {
            where.append(" AND t.user_id = :userId");
            params.addValue("userId", userId);
        }
        if (type != null && !type.isBlank()) {
            where.append(" AND t.type = :type");
            params.addValue("type", enumName(RewardTransactionType.class, type));
        }
        dateRange(where, params, "t.local_date", from, to);
        if (transactionId != null) {
            where.append(" AND t.id = :transactionId");
            params.addValue("transactionId", transactionId);
        }
        List<AdminRewardViews.Transaction> rows = jdbc.query("""
                SELECT t.id, t.user_id, u.name, u.username, t.type, t.points_delta, t.xp_delta, t.local_date,
                       t.item_code, t.routine_id, t.created_at
                FROM reward_transactions t
                JOIN users u ON u.id = t.user_id
                %s
                ORDER BY t.created_at DESC, t.id DESC
                LIMIT :limit OFFSET :offset
                """.formatted(where), params, TRANSACTION);
        return page(number, length, rows);
    }

    // ---- audit ----

    @Transactional(readOnly = true)
    public AdminRewardViews.Page<AdminRewardViews.Action> actions(Long adminId, Long targetId, String type,
                                                                 LocalDate from, LocalDate to, Long transactionId,
                                                                 int page, int size) {
        int number = Math.max(0, page);
        int length = clamp(size, 20);
        StringBuilder where = new StringBuilder("WHERE TRUE");
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("limit", length + 1).addValue("offset", (long) number * length);
        if (adminId != null) {
            where.append(" AND a.admin_user_id = :adminId");
            params.addValue("adminId", adminId);
        }
        if (targetId != null) {
            where.append(" AND a.target_user_id = :targetId");
            params.addValue("targetId", targetId);
        }
        if (type != null && !type.isBlank()) {
            where.append(" AND a.action_type = :type");
            params.addValue("type", enumName(AdminRewardActionType.class, type));
        }
        // Dates of the action, in UTC.
        if (from != null || to != null) {
            checkRange(from, to);
            if (from != null) {
                where.append(" AND a.created_at >= :fromTs");
                params.addValue("fromTs", Timestamp.from(from.atStartOfDay(ZoneId.of("UTC")).toInstant()));
            }
            if (to != null) {
                where.append(" AND a.created_at < :toTs");
                params.addValue("toTs", Timestamp.from(to.plusDays(1).atStartOfDay(ZoneId.of("UTC")).toInstant()));
            }
        }
        if (transactionId != null) {
            where.append(" AND a.transaction_id = :transactionId");
            params.addValue("transactionId", transactionId);
        }
        List<AdminRewardViews.Action> rows = jdbc.query("""
                SELECT a.id, a.admin_user_id, adm.name AS admin_name, a.target_user_id, tgt.name AS target_name,
                       a.action_type, a.points_delta, a.xp_delta, a.item_code, a.reason, a.transaction_id,
                       a.corrects_action_id, c.id AS corrected_by, a.created_at
                FROM admin_reward_actions a
                LEFT JOIN users adm ON adm.id = a.admin_user_id
                LEFT JOIN users tgt ON tgt.id = a.target_user_id
                LEFT JOIN admin_reward_actions c ON c.corrects_action_id = a.id
                %s
                ORDER BY a.created_at DESC, a.id DESC
                LIMIT :limit OFFSET :offset
                """.formatted(where), params, ACTION);
        return page(number, length, rows);
    }

    // ---- helpers ----

    private static void dateRange(StringBuilder where, MapSqlParameterSource params, String column,
                                  LocalDate from, LocalDate to) {
        if (from == null && to == null) {
            return;
        }
        checkRange(from, to);
        if (from != null) {
            where.append(" AND ").append(column).append(" >= :from");
            params.addValue("from", from);
        }
        if (to != null) {
            where.append(" AND ").append(column).append(" <= :to");
            params.addValue("to", to);
        }
    }

    private static void checkRange(LocalDate from, LocalDate to) {
        if (from != null && to != null) {
            if (to.isBefore(from)) {
                throw refused(HttpStatus.BAD_REQUEST, "Choose a range with from on or before to");
            }
            if (ChronoUnit.DAYS.between(from, to) >= MAX_RANGE_DAYS) {
                throw refused(HttpStatus.BAD_REQUEST, "Choose at most " + MAX_RANGE_DAYS + " days");
            }
        }
    }

    private static <E extends Enum<E>> String enumName(Class<E> type, String value) {
        try {
            return Enum.valueOf(type, value.strip().toUpperCase()).name();
        } catch (IllegalArgumentException unknown) {
            throw refused(HttpStatus.BAD_REQUEST, "Unknown type");
        }
    }

    private static int clamp(int size, int fallback) {
        return size < 1 ? fallback : Math.min(size, MAX_PAGE);
    }

    private static <T> AdminRewardViews.Page<T> page(int number, int length, List<T> rows) {
        boolean more = rows.size() > length;
        return new AdminRewardViews.Page<>(number, length, more, more ? new ArrayList<>(rows.subList(0, length)) : rows);
    }

    private static String likeEscape(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static Long longOrNull(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private static final RowMapper<AdminRewardViews.Member> MEMBER = (rs, row) -> {
        Long xp = longOrNull(rs, "xp_total");
        return new AdminRewardViews.Member(rs.getLong("id"), rs.getString("name"), rs.getString("username"),
                rs.getString("email"), rs.getString("role"), rs.getBoolean("banned"), rs.getBoolean("has_account"),
                longOrNull(rs, "points_balance"), xp, xp == null ? null : RewardRules.level(xp).level());
    };

    private static final RowMapper<AdminRewardViews.Transaction> TRANSACTION = (rs, row) ->
            new AdminRewardViews.Transaction(rs.getLong("id"), rs.getLong("user_id"), rs.getString("name"),
                    rs.getString("username"), rs.getString("type"), rs.getInt("points_delta"), rs.getInt("xp_delta"),
                    rs.getObject("local_date", LocalDate.class), rs.getString("item_code"), longOrNull(rs, "routine_id"),
                    instant(rs, "created_at"));

    private static final RowMapper<AdminRewardViews.Action> ACTION = (rs, row) ->
            new AdminRewardViews.Action(rs.getLong("id"), rs.getLong("admin_user_id"), rs.getString("admin_name"),
                    rs.getLong("target_user_id"), rs.getString("target_name"), rs.getString("action_type"),
                    rs.getInt("points_delta"), rs.getInt("xp_delta"), rs.getString("item_code"), rs.getString("reason"),
                    longOrNull(rs, "transaction_id"), longOrNull(rs, "corrects_action_id"),
                    longOrNull(rs, "corrected_by"), instant(rs, "created_at"));

    private static ResponseStatusException refused(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}

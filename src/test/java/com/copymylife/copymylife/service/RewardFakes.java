package com.copymylife.copymylife.service;

import com.copymylife.copymylife.model.*;
import com.copymylife.copymylife.repository.RewardAccountRepository;
import com.copymylife.copymylife.repository.RewardTransactionRepository;
import com.copymylife.copymylife.repository.RoutineHabitRepository;
import com.copymylife.copymylife.repository.StreakActiveDayRepository;
import com.copymylife.copymylife.repository.StreakDayRepository;
import com.copymylife.copymylife.repository.UserRepository;
import com.copymylife.copymylife.repository.UserRewardItemRepository;
import org.mockito.stubbing.Answer;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

// In-memory stand-ins for the Rewards repositories, with the same unique keys as the tables:
// one ledger row per (user, idempotency key), one streak row per (user, day).
class RewardFakes {

    record LedgerRow(String type, int points, int xp, LocalDate day, Long routineId, Long runId, String key,
                     String itemCode) {
    }

    record StreakRow(StreakDayStatus status, boolean scheduled) {
    }

    final List<LedgerRow> ledger = new ArrayList<>();
    final List<UserRewardItem> owned = new ArrayList<>();
    private long nextItemId = 1;
    final Map<Long, RewardAccount> accounts = new HashMap<>();
    final TreeMap<LocalDate, StreakRow> streakDays = new TreeMap<>();
    // Days seen with a routine planned (streak_active_days).
    final java.util.TreeSet<LocalDate> activeDays = new java.util.TreeSet<>();
    // The user's schedule as findStreakPlanOf returns it; tests change it to edit the schedule.
    List<RoutineHabit> plan = new ArrayList<>();

    final RewardAccountRepository accountRepository = mock(RewardAccountRepository.class);
    final RewardTransactionRepository transactions = mock(RewardTransactionRepository.class);
    final StreakDayRepository streakRepository = mock(StreakDayRepository.class);
    final RoutineHabitRepository routineHabits = mock(RoutineHabitRepository.class);
    final UserRepository users = mock(UserRepository.class);
    final UserRewardItemRepository items = mock(UserRewardItemRepository.class);
    final StreakActiveDayRepository activeDayRepository = mock(StreakActiveDayRepository.class);

    RewardFakes(User... members) {
        for (User member : members) {
            when(users.findByEmail(member.getEmail())).thenReturn(Optional.of(member));
            when(users.findByEmailForUpdate(member.getEmail())).thenReturn(Optional.of(member));
        }
        when(accountRepository.findById(anyLong())).thenAnswer(inv -> Optional.ofNullable(accounts.get(inv.<Long>getArgument(0))));
        when(accountRepository.save(any())).thenAnswer(inv -> {
            RewardAccount account = inv.getArgument(0);
            accounts.put(account.getUser().getId(), account);
            return account;
        });

        when(transactions.insertOnce(anyLong(), anyString(), anyInt(), anyInt(), any(), any(), any(), anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(7);
            if (ledger.stream().anyMatch(row -> row.key().equals(key))) {
                return 0;
            }
            ledger.add(new LedgerRow(inv.getArgument(1), inv.getArgument(2), inv.getArgument(3), inv.getArgument(4),
                    inv.getArgument(5), inv.getArgument(6), key, null));
            return 1;
        });
        when(transactions.insertPurchase(anyLong(), anyInt(), any(), anyString(), anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(4);
            if (ledger.stream().anyMatch(row -> row.key().equals(key))) {
                return 0;
            }
            ledger.add(new LedgerRow("PURCHASE", inv.getArgument(1), 0, inv.getArgument(2), null, null, key,
                    inv.getArgument(3)));
            return 1;
        });
        when(transactions.findByUserIdAndIdempotencyKey(anyLong(), anyString())).thenAnswer(inv -> ledger.stream()
                .filter(row -> row.key().equals(inv.getArgument(1)))
                .findFirst()
                .map(row -> {
                    RewardTransaction grant = mock(RewardTransaction.class);
                    when(grant.getId()).thenReturn((long) ledger.indexOf(row) + 1);
                    when(grant.getItemCode()).thenReturn(row.itemCode());
                    when(grant.getPointsDelta()).thenReturn(row.points());
                    return grant;
                }));
        when(transactions.pointsSpentOn(anyLong(), any())).thenAnswer(inv -> ledger.stream()
                .filter(row -> row.day().equals(inv.getArgument(1)) && row.points() < 0).mapToLong(row -> -row.points()).sum());
        when(transactions.lastDateOf(anyLong(), any())).thenAnswer(inv -> ledger.stream()
                .filter(row -> row.type().equals(inv.<RewardTransactionType>getArgument(1).name()))
                .map(LedgerRow::day).max(Comparator.naturalOrder()).orElse(null));
        when(transactions.rewardedRoutinesOn(anyLong(), any())).thenAnswer(inv -> ledger.stream()
                .filter(row -> row.day().equals(inv.getArgument(1)) && row.routineId() != null)
                .map(LedgerRow::routineId).distinct().toList());
        when(transactions.existsByUserIdAndTypeAndLocalDate(anyLong(), any(), any())).thenAnswer(inv -> ledger.stream()
                .anyMatch(row -> row.type().equals(inv.<RewardTransactionType>getArgument(1).name()) && row.day().equals(inv.getArgument(2))));
        when(transactions.pointsOn(anyLong(), any())).thenAnswer(inv -> ledger.stream()
                .filter(row -> row.day().equals(inv.getArgument(1)) && row.points() > 0).mapToLong(LedgerRow::points).sum());
        when(transactions.xpOn(anyLong(), any())).thenAnswer(inv -> ledger.stream()
                .filter(row -> row.day().equals(inv.getArgument(1))).mapToLong(LedgerRow::xp).sum());

        when(streakRepository.insertOnce(anyLong(), any(), anyString(), anyBoolean())).thenAnswer(inv -> {
            LocalDate day = inv.getArgument(1);
            if (streakDays.containsKey(day)) {
                return 0;
            }
            streakDays.put(day, new StreakRow(StreakDayStatus.valueOf(inv.getArgument(2)), inv.getArgument(3)));
            return 1;
        });
        when(streakRepository.findBetween(anyLong(), any(), any())).thenAnswer(inv -> streakDays
                .subMap(inv.getArgument(1), true, inv.getArgument(2), true).entrySet().stream()
                .map(entry -> {
                    StreakDay day = mock(StreakDay.class);
                    when(day.getLocalDate()).thenReturn(entry.getKey());
                    when(day.getStatus()).thenReturn(entry.getValue().status());
                    when(day.isScheduled()).thenReturn(entry.getValue().scheduled());
                    return day;
                }).toList());
        when(routineHabits.findStreakPlanOf(anyLong())).thenAnswer(inv -> plan);
        when(activeDayRepository.insertOnce(anyLong(), any())).thenAnswer(inv -> activeDays.add(inv.getArgument(1)) ? 1 : 0);
        when(activeDayRepository.findDatesBetween(anyLong(), any(), any())).thenAnswer(inv ->
                new ArrayList<>(activeDays.subSet(inv.getArgument(1), true, inv.getArgument(2), true)));

        when(items.findByUserIdOrderByAcquiredAtAscIdAsc(anyLong())).thenAnswer(inv -> owned.stream()
                .filter(item -> item.getUser().getId().equals(inv.getArgument(0))).toList());
        when(items.findByUserIdAndItemCode(anyLong(), anyString())).thenAnswer(inv -> owned.stream()
                .filter(item -> item.getUser().getId().equals(inv.getArgument(0)) && item.getItemCode().equals(inv.getArgument(1)))
                .findFirst());
        when(items.findByUserIdAndSlotAndEquippedTrue(anyLong(), anyString())).thenAnswer(inv -> owned.stream()
                .filter(item -> item.getUser().getId().equals(inv.getArgument(0)) && item.getSlot().equals(inv.getArgument(1))
                        && item.isEquipped()).toList());
        Answer<UserRewardItem> saveItem = inv -> {
            UserRewardItem item = inv.getArgument(0);
            if (item.getId() == null) {
                if (owned.stream().anyMatch(other -> other.getUser().getId().equals(item.getUser().getId())
                        && other.getItemCode().equals(item.getItemCode()))) {
                    throw new IllegalStateException("uk_user_reward_items_user_item");
                }
                ReflectionTestUtils.setField(item, "id", nextItemId++);
                owned.add(item);
            }
            return item;
        };
        when(items.save(any(UserRewardItem.class))).thenAnswer(saveItem);
        when(items.saveAndFlush(any(UserRewardItem.class))).thenAnswer(saveItem);
    }

    StreakService streakService() {
        return new StreakService(streakRepository, routineHabits, transactions, activeDayRepository);
    }

    // When set, services built here read the time from it instead of the system clock.
    java.time.Clock clock;

    RewardService rewardService(boolean enabled) {
        RewardService service = new RewardService(enabled, accountRepository, transactions, users,
                new UserTimeZone("Asia/Almaty"), streakService());
        if (clock != null) {
            service.useClock(clock);
        }
        return service;
    }

    RewardShopService shopService(boolean enabled) {
        return new RewardShopService(rewardService(enabled), streakService(), accountRepository, transactions, items);
    }

    // ---- fixtures ----

    static User user(Long id, String email, String role) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setRole(role);
        return user;
    }

    // A runnable routine with one habit; repeatDays null means planned every day.
    static List<RoutineHabit> routine(long id, String repeatDays) {
        Routine routine = new Routine();
        routine.setId(id);
        routine.setDurationMinutes(10);
        Habit habit = new Habit();
        habit.setDurationMinutes(10);
        RoutineHabit link = new RoutineHabit();
        link.setRoutine(routine);
        link.setHabit(habit);
        link.setRepeatDays(repeatDays);
        return new ArrayList<>(List.of(link));
    }

    // An account whose Streak counts from `started`, in UTC.
    RewardAccount account(User user, LocalDate started) {
        RewardAccount account = new RewardAccount(user, "UTC", Instant.now());
        account.startStreak(started);
        accounts.put(user.getId(), account);
        return account;
    }
}

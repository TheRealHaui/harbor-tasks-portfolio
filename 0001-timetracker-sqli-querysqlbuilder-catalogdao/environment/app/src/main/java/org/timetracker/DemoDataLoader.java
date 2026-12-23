package org.timetracker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.timetracker.catalog.CatalogDao;
import org.timetracker.config.AppProperties;
import org.timetracker.time.EntrySource;
import org.timetracker.time.TimeEntryDao;
import org.timetracker.user.Role;
import org.timetracker.user.UserDao;
import org.timetracker.user.UserService;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;

/**
 * Fills an empty database with demo data when app.demo-data=true.
 * For trying the application out – never enable this in production.
 */
@Component
@Order(2)
public class DemoDataLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataLoader.class);
    public static final String DEMO_PASSWORD = "demo-password";

    private final AppProperties props;
    private final CatalogDao catalogDao;
    private final UserService userService;
    private final UserDao userDao;
    private final TimeEntryDao timeEntryDao;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate tx;
    private final Clock clock;

    public DemoDataLoader(AppProperties props, CatalogDao catalogDao, UserService userService, UserDao userDao,
                          TimeEntryDao timeEntryDao, PasswordEncoder passwordEncoder, PlatformTransactionManager txm, Clock clock) {
        this.props = props;
        this.catalogDao = catalogDao;
        this.userService = userService;
        this.userDao = userDao;
        this.timeEntryDao = timeEntryDao;
        this.passwordEncoder = passwordEncoder;
        this.tx = new TransactionTemplate(txm);
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!props.isDemoData()) {
            return;
        }
        if (!catalogDao.findClients().isEmpty()) {
            log.info("Demo data requested but database is not empty – skipping");
            return;
        }
        log.warn("Loading DEMO DATA (app.demo-data=true)");
        tx.executeWithoutResult(s -> load());
    }

    private void load() {
        LocalDateTime now = LocalDateTime.now(clock);
        String hash = passwordEncoder.encode(DEMO_PASSWORD);
        List<Long> users = new ArrayList<>();
        users.add(demoUser("alice", "Alice Berger", EnumSet.of(Role.USER), hash));
        users.add(demoUser("bob", "Bob Huber", EnumSet.of(Role.USER), hash));
        users.add(demoUser("clara", "Clara Novak", EnumSet.of(Role.USER), hash));
        users.add(demoUser("erik", "Erik Exporter", EnumSet.of(Role.USER, Role.EXPORTER), hash));

        long acme = catalogDao.insertClient("ACME Corp", now);
        long globex = catalogDao.insertClient("Globex", now);
        long internal = catalogDao.insertClient("Internal", now);

        record P(long id, long[] tasks, boolean billable) { }
        List<P> projects = new ArrayList<>();
        long web = catalogDao.insertProject(acme, "Website Relaunch", "ACM-01", true, now);
        projects.add(new P(web, tasks(web, now, "Backend", "Frontend", "Meetings"), true));
        long app = catalogDao.insertProject(acme, "Mobile App", "ACM-02", true, now);
        projects.add(new P(app, tasks(app, now, "Development", "Testing"), true));
        long cons = catalogDao.insertProject(globex, "Consulting", "GLX-01", true, now);
        projects.add(new P(cons, tasks(cons, now, "Workshops", "Reporting"), true));
        long admin = catalogDao.insertProject(internal, "Administration", null, false, now);
        projects.add(new P(admin, tasks(admin, now, "E-mail", "Planning"), false));
        long training = catalogDao.insertProject(internal, "Training", null, false, now);
        projects.add(new P(training, new long[0], false));

        String[] texts = {"Implementation", "Code review", "Bug fixing", "Customer call", "Documentation",
                "Sprint planning", "Refactoring", "Deployment", "Requirements", "Testing"};
        Random rnd = new Random(42);
        LocalDate today = LocalDate.now(clock);
        int count = 0;
        for (LocalDate d = today.minusDays(150); d.isBefore(today); d = d.plusDays(1)) {
            if (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) {
                continue;
            }
            for (long userId : users) {
                if (rnd.nextInt(10) == 0) {
                    continue; // day off
                }
                LocalTime t = LocalTime.of(8, rnd.nextInt(4) * 15);
                int blocks = 2 + rnd.nextInt(3);
                for (int b = 0; b < blocks; b++) {
                    P p = projects.get(rnd.nextInt(projects.size()));
                    Long task = p.tasks.length == 0 ? null : p.tasks[rnd.nextInt(p.tasks.length)];
                    int minutes = 30 + rnd.nextInt(12) * 15;
                    LocalTime end = t.plusMinutes(minutes);
                    if (end.isBefore(t) || end.isAfter(LocalTime.of(20, 0))) {
                        break;
                    }
                    timeEntryDao.insert(userId, p.id, task, d, d.atTime(t), d.atTime(end), minutes * 60L,
                            texts[rnd.nextInt(texts.length)], p.billable, rnd.nextInt(5) == 0 ? EntrySource.TIMER : EntrySource.MANUAL,
                            null, now);
                    count++;
                    t = end.plusMinutes(rnd.nextInt(3) * 15);
                }
            }
        }
        log.warn("Demo data loaded: {} users (password '{}'), {} entries", users.size(), DEMO_PASSWORD, count);
    }

    private long demoUser(String username, String name, EnumSet<Role> roles, String hash) {
        userService.create(username, name, username + "@example.com", roles, DEMO_PASSWORD);
        long id = userDao.findByUsername(username).orElseThrow().getId();
        userDao.updatePassword(id, hash, false);
        return id;
    }

    private long[] tasks(long projectId, LocalDateTime now, String... names) {
        long[] ids = new long[names.length];
        for (int i = 0; i < names.length; i++) {
            ids[i] = catalogDao.insertTask(projectId, names[i], now);
        }
        return ids;
    }
}

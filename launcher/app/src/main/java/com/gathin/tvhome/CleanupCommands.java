package com.gathin.tvhome;

import java.util.Collections;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Every command TV cleanup sends to the TV's adbd, and the only class allowed to call {@link TvAdb#shell}
 * (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, Safety → Never a general shell). A command is one of {@link Command},
 * and its one argument, when it has one, is a package name that matches {@code [A-Za-z0-9_.]+} and is in the matched
 * reviewed profile or the journal. No string from a screen, the phone page or the network reaches {@code shell:}.
 */
final class CleanupCommands {
    static final Pattern PACKAGE = Pattern.compile("[A-Za-z0-9_.]+");

    enum Command {
        /** Who adbd runs us as: {@code uid=2000(shell)} is what lets cleanup disable packages. */
        IDENTITY("id", false),
        // Read-only inspection, cleanup/inventory.py's command set.
        FEATURES("pm list features", false),
        SERIAL("getprop ro.serialno", false),
        MODEL("getprop ro.product.model", false),
        MANUFACTURER("getprop ro.product.manufacturer", false),
        PRODUCT("getprop ro.product.name", false),
        BOARD("getprop ro.product.board", false),
        FINGERPRINT("getprop ro.build.fingerprint", false),
        CURRENT_USER("am get-current-user", false),
        PACKAGES("pm list packages --user 0", false),
        PACKAGE_DUMP("dumpsys package packages", false),   // inventory.py reads the same section out of the whole report
        HOME("cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME", false),
        LAUNCHERS("cmd package query-activities --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME", false),
        PROCESSES("ps -A -n -o UID,NAME", false),
        // Changes, each to one package of the matched profile or the journal, for user 0 only.
        DISABLE("pm disable-user --user 0 %p", true),
        ENABLE("pm enable --user 0 %p", true),
        DEFAULT_STATE("pm default-state --user 0 %p", true),
        // Homeboard's own permission, the one its screensaver and Home button already ask for.
        GRANT_SELF("pm grant %self android.permission.WRITE_SECURE_SETTINGS", false);

        final String template;
        final boolean takesPackage;
        Command(String template, boolean takesPackage) { this.template = template; this.takesPackage = takesPackage; }
    }

    private final TvAdb adb;
    /** Packages a command may name: the matched profile's and the journal's, nothing else. */
    private final Set<String> allowed;

    /** This app's own package, for GRANT_SELF only; checked like any package name. */
    private final String self;

    CleanupCommands(TvAdb adb, Set<String> allowed) { this(adb, allowed, null); }

    CleanupCommands(TvAdb adb, Set<String> allowed, String self) {
        this.adb = adb;
        this.allowed = Collections.unmodifiableSet(allowed);
        if (self != null && !PACKAGE.matcher(self).matches()) throw new IllegalArgumentException("not a package name");
        this.self = self;
    }

    /** A new set of allowed packages (the matched profile's and the journal's) over the same connection. */
    CleanupCommands allowing(Set<String> packages) { return new CleanupCommands(adb, packages, self); }

    /** The exact text sent after {@code shell:}, or an IllegalArgumentException; never runs anything. */
    String build(Command command, String packageName) {
        if (!command.takesPackage) {
            if (packageName != null) throw new IllegalArgumentException(command + " takes no package");
            if (command == Command.GRANT_SELF) {
                if (self == null) throw new IllegalArgumentException("no own package to grant");
                return command.template.replace("%self", self);
            }
            return command.template;
        }
        if (packageName == null || !PACKAGE.matcher(packageName).matches())
            throw new IllegalArgumentException("not a package name");
        if (!allowed.contains(packageName)) throw new IllegalArgumentException("not in the profile or the journal");
        return command.template.replace("%p", packageName);
    }

    String run(Command command) throws Exception { return adb.shell(build(command, null)); }

    String run(Command command, String packageName) throws Exception {
        String text = build(command, packageName);
        Cut now = command == Command.DISABLE ? cut : null;
        if (now == null) return adb.shell(text);
        cut = null;
        if (now == Cut.AFTER) adb.shell(text);
        adb.close();
        throw new java.io.IOException("the rehearsal closed the connection " + now);
    }

    /** The debug rehearsal's one lost reply: the connection closes before or after the next DISABLE is sent. Nothing in a
     *  release build sets it, and whoever sets it still sends no command of its own. */
    enum Cut { BEFORE, AFTER }
    static volatile Cut cut;
}

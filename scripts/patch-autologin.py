#!/usr/bin/env python3
"""Offline client: skip the login screen. When the launcher passes -Ddarkan.autologin=<character>, Login.pulseLogin()
presses "Log In" once for that character after the login screen has been up for ~1.5 s (the offline server ignores the
typed name and password anyway, it plays darkan.character). Once per run, so logging out returns to the normal screen.
UNTESTED on device."""
import sys
from pathlib import Path

p = Path(sys.argv[1]) / "Login.java"
s = p.read_text()
old = "\tstatic void pulseLogin() {\n"
if s.count(old) != 1:
    raise SystemExit("Login.pulseLogin not found exactly once")
new = ("\tprivate static boolean autoLoginDone;\n"
       "\tprivate static long autoLoginSince;\n\tprivate static String autoLoginSeen = \"\";\n\n"
       "\tprivate static void autoLogin() {\n"
       "\t\tif (autoLoginDone)\n\t\t\treturn;\n"
       "\t\tString name = System.getProperty(\"darkan.autologin\", \"\");\n"
       "\t\tif (name.isEmpty()) {\n\t\t\tautoLoginDone = true;\n\t\t\treturn;\n\t\t}\n"
       "\t\tString seen = client.GAME_STATE + \"/\" + getLoginStage() + \"/\" + getLobbyStage();\n"
       "\t\tif (!seen.equals(autoLoginSeen)) {\n\t\t\tautoLoginSeen = seen;\n\t\t\tautoLoginSince = 0L;\n\t\t\tSystem.out.println(\"[autologin] state \" + seen);\n\t\t}\n"
       "\t\tboolean screen = client.GAME_STATE == GameState.UNK_5 || client.GAME_STATE == GameState.UNK_10;\n"
       "\t\tif (!screen || getLoginStage() != LoginStage.NONE_2 || getLobbyStage() != LobbyStage.LOGGED_OUT)\n\t\t\treturn;\n"
       "\t\tlong now = System.currentTimeMillis();\n"
       "\t\tif (autoLoginSince == 0L) {\n\t\t\tautoLoginSince = now;\n\t\t\treturn;\n\t\t}\n"
       "\t\tif (now - autoLoginSince < 1500L)\n\t\t\treturn;\n"
       "\t\tautoLoginDone = true;\n"
       "\t\tSystem.out.println(\"[autologin] logging in as \" + name);\n"
       "\t\tMaterialProp35.lobbyLogin(name, \"offline\");\n"
       "\t}\n\n"
       "\tstatic void pulseLogin() {\n\t\tautoLogin();\n")
p.write_text(s.replace(old, new, 1))

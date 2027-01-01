#!/usr/bin/env python3
"""Prova l'APK release (con R8) su un emulatore: apre l'app, usa le schermate, controlla che non si chiuda."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "it.clubaudiolibro.taskshelf"
HOME = "it.clubaudiolibro.provawidget"


def adb(*args):
    return subprocess.run(["adb", *args], check=True, capture_output=True, text=True, errors="replace").stdout


def nodes():
    for _ in range(5):
        try:
            # se lo schermo non sta mai fermo il dump non scrive il file: meglio un errore che uno vecchio
            adb("shell", "rm", "-f", "/sdcard/ui.xml")
            adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
            return list(ET.fromstring(adb("shell", "cat", "/sdcard/ui.xml")).iter("node"))
        except (subprocess.CalledProcessError, ET.ParseError):
            time.sleep(2)
    raise SystemExit("impossibile leggere lo schermo")


def find(label, timeout=40):
    end = time.time() + timeout
    while time.time() < end:
        for n in nodes():
            if label in (n.get("text"), n.get("content-desc")):
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
                return (x1 + x2) // 2, (y1 + y2) // 2
        time.sleep(1)
    seen = [n.get("text") or n.get("content-desc") for n in nodes()]
    raise SystemExit(f"non trovo «{label}». Sullo schermo: {[s for s in seen if s]}")


def tap(label):
    x, y = find(label)
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1)


def scroll_to(label):
    """Le pagine lunghe non stanno tutte nello schermo piccolo dell'emulatore."""
    width, height = map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1])
    for _ in range(8):
        if any(label in (n.get("text"), n.get("content-desc")) for n in nodes()):
            return
        adb("shell", "input", "swipe", str(width // 2), str(height * 7 // 10), str(width // 2), str(height * 4 // 10), "400")
        time.sleep(1)


def type_text(text):
    adb("shell", "input", "text", text.replace(" ", "%s"))
    time.sleep(1)


def check_still(where):
    """A schermo fermo l'app non deve ridisegnare di continuo (batteria)."""
    time.sleep(2)
    adb("shell", "dumpsys", "gfxinfo", PKG, "reset")
    time.sleep(3)
    frames = int(re.search(r"Total frames rendered: (\d+)", adb("shell", "dumpsys", "gfxinfo", PKG)).group(1))
    if frames > 60:
        raise SystemExit(f"{where}: lo schermo si ridisegna di continuo ({frames} fotogrammi in 3 secondi)")


def start(*extra):
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity", *extra)


def widget():
    """Il widget posato su una finta Home (prova-widget/) e toccato davvero."""
    adb("install", "-r", sys.argv[2])
    adb("shell", "appwidget", "grantbind", "--package", HOME, "--user", "0")
    adb("shell", "am", "start", "-W", "-n", f"{HOME}/.HomeActivity")
    tap("Cambia lista, ora Oggi")
    tap("Cose da fare")
    find("Cambia lista, ora Cose da fare")
    tap("Aggiungi un'attività")
    type_text("Dal widget")
    adb("shell", "input", "keyevent", "ENTER")
    # una volta per la tastiera e una per la finestra; se ne servono di più l'app sta trattenendo «indietro»
    for _ in range(2):
        adb("shell", "input", "keyevent", "BACK")
        time.sleep(2)
    if any(n.get("content-desc") == "Salva attività" for n in nodes()):
        print(adb("shell", "dumpsys", "input_method")[:1500])
        print("\n".join(r for r in adb("shell", "dumpsys", "activity", "activities").splitlines() if "Hist" in r or "Resumed" in r))
        raise SystemExit("l'aggiunta rapida non si chiude con «indietro»")
    tap("Metti la stella a Dal widget")
    find("Togli la stella a Dal widget")
    tap("Completa Dal widget")
    find("Niente da fare qui")
    tap("Aggiorna")
    tap("Impostazioni del widget")
    tap("Trasparente")
    tap("Importanti")
    find("Cambia lista, ora Importanti")
    # e di nuovo, dopo la scelta dalle impostazioni
    tap("Cambia lista, ora Importanti")
    tap("Oggi")
    find("Cambia lista, ora Oggi")


def main():
    adb("install", "-r", sys.argv[1])
    adb("shell", "pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS")
    adb("logcat", "-c")
    start()

    find("Mattina")
    check_still("Oggi")
    tap("Nuova attività")
    type_text("Prova uno")
    adb("shell", "input", "keyevent", "ENTER")
    adb("shell", "input", "keyevent", "BACK")
    adb("shell", "input", "keyevent", "BACK")
    find("Senza orario")
    tap("Prova uno")
    find("Quando ricordarmelo")
    scroll_to("Nuova sottoattività")
    tap("Nuova sottoattività")
    type_text("Passo")
    adb("shell", "input", "keyevent", "ENTER")
    find("Completa: Passo")
    adb("shell", "input", "keyevent", "BACK")
    tap("Indietro")

    tap("Liste")
    tap("Cose da fare")
    find("Prova uno")

    # due sottolivelli, dalle impostazioni della lista
    tap("Opzioni")
    tap("Modifica lista")
    find("Salva")
    check_still("Modifica lista")
    scroll_to("2")
    tap("2")
    tap("Salva")
    tap("Espandi Prova uno")
    find("Completa: Passo")
    tap("Prova uno")
    scroll_to("Espandi Passo")
    tap("Espandi Passo")
    scroll_to("Nuova sottoattività in Passo")
    tap("Nuova sottoattività in Passo")
    type_text("Dettaglio")
    adb("shell", "input", "keyevent", "ENTER")
    find("Completa: Dettaglio")
    adb("shell", "input", "keyevent", "BACK")
    tap("Indietro")
    find("Completa: Dettaglio")
    tap("Comprimi Passo")
    tap("Comprimi Prova uno")
    tap("Calendario")
    check_still("Calendario")
    tap("Liste")
    tap("Impostazioni")
    scroll_to("Copia settimanale")
    find("Copia settimanale")
    tap("Indietro")

    # un promemoria vero: la sveglia è impostata nel sistema
    tap("Oggi")
    tap("Prova uno")
    tap("Sera")
    time.sleep(2)
    if PKG not in adb("shell", "dumpsys", "alarm"):
        raise SystemExit("la sveglia del promemoria non c'è")

    # chiusa e riaperta: i dati ci sono ancora
    adb("shell", "am", "force-stop", PKG)
    start()
    tap("Liste")
    tap("Cose da fare")
    tap("Completa Prova uno")
    find("Completate, 1")
    # quella che apre il widget
    start("-a", f"{PKG}.VISTA", "-d", "taskshelf://apri/oggi")
    find("Mattina")
    if "TaskWidgetReceiver" not in adb("shell", "dumpsys", "appwidget"):
        raise SystemExit("il widget non è nell'elenco del telefono")

    widget()

    crashes = adb("logcat", "-d", "-b", "crash")
    if PKG in crashes:
        print(crashes)
        raise SystemExit("l'app è andata in errore")
    print("Prova dell'APK release superata")


if __name__ == "__main__":
    main()

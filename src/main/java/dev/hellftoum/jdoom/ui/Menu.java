package dev.hellftoum.jdoom.ui;

import dev.hellftoum.jdoom.play.Skill;
import dev.hellftoum.jdoom.render.Screen;

import java.awt.event.KeyEvent;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Le menu de Doom (m_menu.c) avec ses images d'origine (lumps M_*) : principal, épisode,
 * difficulté, options, volume, pages d'aide ; crâne clignotant, raccourcis par lettre, questions
 * « Y/N ». Positions, sons et comportement de M_Responder et M_Drawer.
 * <p>
 * Charger et sauvegarder : six emplacements, nom saisi au clavier (24 caractères), sauvegarde
 * et chargement rapides (F6, F9), comme M_LoadGame, M_SaveGame, M_QuickSave, M_QuickLoad.
 * <p>
 * Écarts assumés : « Détail graphique » choisit la résolution (haut : 640×400, bas : 320×200 ;
 * dans Doom, le détail bas divisait la largeur par deux) ; « Taille de l'écran » est retirée
 * (une seule taille de vue).
 */
public final class Menu {

    /** Ce que le menu demande au reste du jeu (g_game.c, d_main.c, s_sound.c). */
    public interface Host {
        /** Une partie est en cours (usergame). */
        boolean inGame();

        /** G_DeferedInitNew : épisode 1 à 4. */
        void newGame(int episode, Skill skill);

        /** D_StartTitle : fin de la partie, retour à l'écran titre. */
        void endGame();

        /** I_Quit, après le son d'adieu. */
        void quit();

        /** Son d'interface, à plein volume. */
        void sound(String lump);

        /** Réglages modifiés : les appliquer et les enregistrer. */
        void settingsChanged();

        /** Détail graphique (R_SetViewSize) : la résolution a changé. */
        void detailChanged();

        /** Une partie est en cours et dans un niveau : on peut sauvegarder (usergame, GS_LEVEL). */
        boolean canSave();

        /** G_SaveGame. */
        void saveGame(int slot, String description);

        /** G_LoadGame : null si tout va bien, sinon la raison de l'échec. */
        String loadGame(int slot);

        /** Description d'un emplacement, ou null s'il est vide. */
        String slotDescription(int slot);

        /** Message affiché en haut de la vue (players[].message). */
        void playerMessage(String text);

        /** Compteur de tics du jeu (gametic), pour choisir le message et le son pour quitter. */
        int gameTic();
    }

    static final int LINEHEIGHT = 16, SKULLXOFF = -32;
    private static final String[] SKULL = {"M_SKULL1", "M_SKULL2"};
    private static final String[] QUIT_SOUNDS = {"DSPLDETH", "DSDMPAIN", "DSPOPAIN", "DSSLOP", "DSTELEPT",
        "DSPOSIT1", "DSPOSIT3", "DSSGTATK"};

    /** menuitem_t : status -1 rien, 1 choix, 2 curseur (gauche/droite). */
    record Item(int status, String lump, char alpha, IntConsumer routine) { }

    /** menu_t. */
    static final class Def {
        final List<Item> items;
        final Def prev;
        final Runnable draw;
        final int x, y;
        int lastOn;

        Def(List<Item> items, Def prev, Runnable draw, int x, int y, int lastOn) {
            this.items = items;
            this.prev = prev;
            this.draw = draw;
            this.x = x;
            this.y = y;
            this.lastOn = lastOn;
        }
    }

    private final Host host;
    private final Settings settings;
    private Screen screen;

    // non final : les lambdas des entrées désignent des menus définis plus loin
    Def mainDef, epiDef, newDef, optionsDef, soundDef, readDef1, readDef2, loadDef, saveDef;

    boolean active;
    Def current;
    int itemOn;
    private int whichSkull, skullAnimCounter = 10;
    private int episode;

    // M_StartMessage
    String message;
    private boolean messageNeedsInput;
    private IntConsumer messageRoutine;
    private boolean messageLastMenuActive;
    private int quitTimer = -1;

    // emplacements de sauvegarde (savegamestrings) et saisie d'un nom (saveStringEnter)
    static final int SLOTS = 6, SAVESTRINGSIZE = 24;
    final String[] saveStrings = new String[SLOTS];
    private final boolean[] slotUsed = new boolean[SLOTS];
    boolean saveStringEnter;
    private int saveSlot;
    private String saveOldString;
    /** -1 : aucun ; -2 : le prochain emplacement choisi deviendra celui de la sauvegarde rapide. */
    int quickSaveSlot = -1;

    public Menu(Host host, Settings settings) {
        this.host = host;
        this.settings = settings;
        mainDef = new Def(List.of(
            new Item(1, "M_NGAME", 'n', c -> newGameMenu()),
            new Item(1, "M_OPTION", 'o', c -> setup(optionsDef)),
            new Item(1, "M_LOADG", 'l', c -> loadGameMenu()),
            new Item(1, "M_SAVEG", 's', c -> saveGameMenu()),
            new Item(1, "M_RDTHIS", 'r', c -> setup(readDef1)),
            new Item(1, "M_QUITG", 'q', c -> quitDoom())),
            null, () -> screen.drawPatch("M_DOOM", 94, 2), 97, 64, 0);
        epiDef = new Def(List.of(
            new Item(1, "M_EPI1", 'k', this::chooseEpisode),
            new Item(1, "M_EPI2", 't', this::chooseEpisode),
            new Item(1, "M_EPI3", 'i', this::chooseEpisode),
            new Item(1, "M_EPI4", 't', this::chooseEpisode)),
            mainDef, () -> screen.drawPatch("M_EPISOD", 54, 38), 48, 63, 0);
        newDef = new Def(List.of(
            new Item(1, "M_JKILL", 'i', this::chooseSkill),
            new Item(1, "M_ROUGH", 'h', this::chooseSkill),
            new Item(1, "M_HURT", 'h', this::chooseSkill),
            new Item(1, "M_ULTRA", 'u', this::chooseSkill),
            new Item(1, "M_NMARE", 'n', this::chooseSkill)),
            epiDef, () -> {
                screen.drawPatch("M_NEWG", 96, 14);
                screen.drawPatch("M_SKILL", 54, 38);
            }, 48, 63, 2);
        optionsDef = new Def(List.of(
            new Item(1, "M_ENDGAM", 'e', c -> endGame()),
            new Item(1, "M_MESSG", 'm', c -> changeMessages()),
            new Item(1, "M_DETAIL", 'g', c -> changeDetail()),
            new Item(2, "M_MSENS", 'm', this::changeSensitivity),
            new Item(-1, "", '\0', null),
            new Item(1, "M_SVOL", 's', c -> setup(soundDef))),
            mainDef, this::drawOptions, 60, 37, 0);
        soundDef = new Def(List.of(
            new Item(2, "M_SFXVOL", 's', this::sfxVolume),
            new Item(-1, "", '\0', null),
            new Item(2, "M_MUSVOL", 'm', this::musicVolume),
            new Item(-1, "", '\0', null)),
            optionsDef, this::drawSound, 80, 64, 0);
        readDef1 = new Def(List.of(new Item(1, "", '\0', c -> setup(readDef2))),
            mainDef, () -> screen.drawPatch("HELP1", 0, 0), 280, 185, 0);
        readDef2 = new Def(List.of(new Item(1, "", '\0', c -> finishReadThis())),
            readDef1, () -> screen.drawPatch("CREDIT", 0, 0), 330, 175, 0);
        java.util.List<Item> loadItems = new java.util.ArrayList<>(), saveItems = new java.util.ArrayList<>();
        for (int i = 0; i < SLOTS; i++) {
            loadItems.add(new Item(1, "", (char) ('1' + i), this::loadSelect));
            saveItems.add(new Item(1, "", (char) ('1' + i), this::saveSelect));
        }
        loadDef = new Def(loadItems, mainDef, () -> drawSaveLoad("M_LOADG"), 80, 54, 0);
        saveDef = new Def(saveItems, mainDef, () -> drawSaveLoad("M_SAVEG"), 80, 54, 0);
        current = mainDef;
    }

    public boolean active() {
        return active;
    }

    /** Une question ou une information est affichée (le jeu attend la réponse). */
    public boolean showingMessage() {
        return message != null;
    }

    // ================================================================== ouverture, fermeture

    /** M_StartControlPanel. */
    public void open() {
        if (active) return;
        active = true;
        current = mainDef;
        itemOn = current.lastOn;
    }

    /** M_ClearMenus. */
    public void close() {
        active = false;
    }

    private void setup(Def def) {
        current = def;
        itemOn = def.lastOn;
    }

    private void startMessage(String text, IntConsumer routine, boolean needsInput) {
        messageLastMenuActive = active;
        message = text;
        messageRoutine = routine;
        messageNeedsInput = needsInput;
        active = true;
    }

    // ================================================================== charger, sauvegarder

    /** M_ReadSaveStrings. */
    private void readSaveStrings() {
        for (int i = 0; i < SLOTS; i++) {
            String d = host.slotDescription(i);
            slotUsed[i] = d != null;
            saveStrings[i] = d != null ? d : Texts.EMPTYSTRING;
        }
    }

    private void loadGameMenu() {
        setup(loadDef);
        readSaveStrings();
    }

    private void saveGameMenu() {
        if (!host.inGame()) {
            startMessage(Texts.SAVEDEAD, null, false);
            return;
        }
        if (!host.canSave()) return;
        setup(saveDef);
        readSaveStrings();
    }

    /** M_LoadSelect : un emplacement vide ne se choisit pas. */
    private void loadSelect(int slot) {
        if (!slotUsed[slot]) return;
        String error = host.loadGame(slot);
        close();
        if (error != null) startMessage(String.format(Texts.LOADFAILED, error.toUpperCase()), null, false);
    }

    /** M_SaveSelect : on saisit le nom, en partant de l'ancien (vide si l'emplacement l'était). */
    private void saveSelect(int slot) {
        saveStringEnter = true;
        saveSlot = slot;
        saveOldString = saveStrings[slot];
        if (!slotUsed[slot]) saveStrings[slot] = "";
    }

    /** M_DoSave. */
    private void doSave(int slot) {
        host.saveGame(slot, saveStrings[slot]);
        close();
        if (quickSaveSlot == -2) quickSaveSlot = slot;
    }

    /** F2 : le menu de sauvegarde (M_StartControlPanel + M_SaveGame). */
    public void openSaveMenu() {
        open();
        host.sound("DSSWTCHN");
        saveGameMenu();
    }

    /** F3 : le menu de chargement. */
    public void openLoadMenu() {
        open();
        host.sound("DSSWTCHN");
        loadGameMenu();
    }

    /** F6 : M_QuickSave. */
    public void quickSave() {
        if (!host.inGame()) {
            host.sound("DSOOF");
            return;
        }
        if (!host.canSave()) return;
        if (quickSaveSlot < 0) {
            open();
            readSaveStrings();
            setup(saveDef);
            quickSaveSlot = -2;                       // le prochain emplacement choisi
            return;
        }
        readSaveStrings();
        startMessage(String.format(Texts.QSPROMPT, saveStrings[quickSaveSlot]), key -> {
            if (isYes(key)) {
                doSave(quickSaveSlot);
                host.sound("DSSWTCHX");
            }
        }, true);
    }

    /** F9 : M_QuickLoad. */
    public void quickLoad() {
        if (quickSaveSlot < 0) {
            startMessage(Texts.QSAVESPOT, null, false);
            return;
        }
        readSaveStrings();
        startMessage(String.format(Texts.QLPROMPT, saveStrings[quickSaveSlot]), key -> {
            if (isYes(key)) {
                loadSelect(quickSaveSlot);
                host.sound("DSSWTCHX");
            }
        }, true);
    }

    /** Ce qu'affiche un emplacement des menus charger / sauvegarder (savegamestrings). */
    public String slotString(int slot) {
        return saveStrings[slot];
    }

    /** Emplacement de la sauvegarde rapide (-1 : aucun). */
    public int quickSaveSlot() {
        return quickSaveSlot;
    }

    /** Un nom est en cours de saisie : les caractères tapés vont dans {@link #typed}. */
    public boolean editing() {
        return saveStringEnter;
    }

    /** Un caractère tapé pendant la saisie d'un nom de sauvegarde (M_Responder, saveStringEnter). */
    public void typed(char ch) {
        if (!saveStringEnter) return;
        ch = Character.toUpperCase(ch);
        if (ch != ' ' && (ch < '!' || ch > '_')) return;       // hors de la police STCFN
        String s = saveStrings[saveSlot];
        if (s.length() < SAVESTRINGSIZE - 1 && screen != null && screen.textWidth(s) < (SAVESTRINGSIZE - 2) * 8) {
            saveStrings[saveSlot] = s + ch;
        }
    }

    // ================================================================== actions des entrées

    private void newGameMenu() {
        setup(epiDef);
    }

    private void chooseEpisode(int choice) {
        episode = choice;
        setup(newDef);
    }

    private void chooseSkill(int choice) {
        if (choice == Skill.NIGHTMARE.ordinal()) {
            startMessage(Texts.NIGHTMARE, key -> {
                if (isYes(key)) startGame(Skill.NIGHTMARE);
            }, true);
            return;
        }
        startGame(Skill.values()[choice]);
    }

    private void startGame(Skill skill) {
        close();
        host.newGame(episode + 1, skill);
    }

    private void endGame() {
        if (!host.inGame()) {
            host.sound("DSOOF");
            return;
        }
        startMessage(Texts.ENDGAME, key -> {
            if (!isYes(key)) return;
            current.lastOn = itemOn;
            close();
            host.endGame();
        }, true);
    }

    private void changeMessages() {
        settings.showMessages = !settings.showMessages;
        host.playerMessage(settings.showMessages ? Texts.MSGON : Texts.MSGOFF);
        host.settingsChanged();
    }

    /** M_ChangeDetail. */
    public void changeDetail() {
        settings.hiRes = !settings.hiRes;
        host.detailChanged();
        host.playerMessage(settings.hiRes ? Texts.DETAILHI : Texts.DETAILLO);
        host.settingsChanged();
    }

    private void changeSensitivity(int choice) {
        if (choice == 0 && settings.mouseSensitivity > 0) settings.mouseSensitivity--;
        if (choice == 1 && settings.mouseSensitivity < 9) settings.mouseSensitivity++;
        host.settingsChanged();
    }

    private void sfxVolume(int choice) {
        if (choice == 0 && settings.sfxVolume > 0) settings.sfxVolume--;
        if (choice == 1 && settings.sfxVolume < 15) settings.sfxVolume++;
        host.settingsChanged();
    }

    private void musicVolume(int choice) {
        if (choice == 0 && settings.musicVolume > 0) settings.musicVolume--;
        if (choice == 1 && settings.musicVolume < 15) settings.musicVolume++;
        host.settingsChanged();
    }

    private void finishReadThis() {
        setup(mainDef);
    }

    /** M_QuitDOOM : un message tiré au sort, puis un cri d'adieu avant de fermer. */
    private void quitDoom() {
        int tic = host.gameTic();
        String text = Texts.QUIT.get((tic >> 2) % Texts.QUIT.size()) + "\n\n" + Texts.DOSY;
        startMessage(text, key -> {
            if (!isYes(key)) return;
            host.sound(QUIT_SOUNDS[(host.gameTic() >> 2) & 7]);
            quitTimer = 53;                               // I_WaitVBL(105) : 105/70 s, soit 53 tics
        }, true);
    }

    private static boolean isYes(int key) {
        return key == KeyEvent.VK_Y || key == KeyEvent.VK_O;
    }

    // ================================================================== touches (M_Responder)

    /** Traite une touche ; vrai si le menu l'a prise. */
    public boolean responder(int key) {
        if (quitTimer >= 0) return true;
        if (saveStringEnter) {
            switch (key) {
                case KeyEvent.VK_BACK_SPACE -> {
                    String s = saveStrings[saveSlot];
                    if (!s.isEmpty()) saveStrings[saveSlot] = s.substring(0, s.length() - 1);
                }
                case KeyEvent.VK_ESCAPE -> {
                    saveStringEnter = false;
                    saveStrings[saveSlot] = saveOldString;
                }
                case KeyEvent.VK_ENTER -> {
                    saveStringEnter = false;
                    if (!saveStrings[saveSlot].isEmpty()) doSave(saveSlot);
                }
                default -> { }                          // les caractères arrivent par typed()
            }
            return true;
        }
        if (message != null) {
            if (messageNeedsInput && !(key == KeyEvent.VK_SPACE || key == KeyEvent.VK_N || isYes(key)
                || key == KeyEvent.VK_ESCAPE)) return false;
            active = messageLastMenuActive;
            message = null;
            IntConsumer routine = messageRoutine;
            messageRoutine = null;
            if (routine != null) routine.accept(key);
            if (quitTimer < 0) active = false;
            host.sound("DSSWTCHX");
            return true;
        }
        if (!active) {
            if (key == KeyEvent.VK_ESCAPE) {
                open();
                host.sound("DSSWTCHN");
                return true;
            }
            return false;
        }
        List<Item> items = current.items;
        switch (key) {
            case KeyEvent.VK_DOWN -> {
                do {
                    itemOn = itemOn + 1 > items.size() - 1 ? 0 : itemOn + 1;
                } while (items.get(itemOn).status() == -1);
                host.sound("DSPSTOP");
            }
            case KeyEvent.VK_UP -> {
                do {
                    itemOn = itemOn == 0 ? items.size() - 1 : itemOn - 1;
                } while (items.get(itemOn).status() == -1);
                host.sound("DSPSTOP");
            }
            case KeyEvent.VK_LEFT -> {
                Item it = items.get(itemOn);
                if (it.routine() != null && it.status() == 2) {
                    host.sound("DSSTNMOV");
                    it.routine().accept(0);
                }
            }
            case KeyEvent.VK_RIGHT -> {
                Item it = items.get(itemOn);
                if (it.routine() != null && it.status() == 2) {
                    host.sound("DSSTNMOV");
                    it.routine().accept(1);
                }
            }
            case KeyEvent.VK_ENTER -> {
                Item it = items.get(itemOn);
                if (it.routine() != null && it.status() > 0) {
                    current.lastOn = itemOn;
                    if (it.status() == 2) {
                        it.routine().accept(1);
                        host.sound("DSSTNMOV");
                    } else {
                        it.routine().accept(itemOn);
                        host.sound("DSPISTOL");
                    }
                }
            }
            case KeyEvent.VK_ESCAPE -> {
                current.lastOn = itemOn;
                close();
                host.sound("DSSWTCHX");
            }
            case KeyEvent.VK_BACK_SPACE -> {
                current.lastOn = itemOn;
                if (current.prev != null) {
                    current = current.prev;
                    itemOn = current.lastOn;
                    host.sound("DSSWTCHN");
                }
            }
            default -> {
                char ch = Character.toLowerCase((char) key);
                for (int k = 1; k <= items.size(); k++) {
                    int i = (itemOn + k) % items.size();
                    if (items.get(i).alpha() == ch) {
                        itemOn = i;
                        host.sound("DSPSTOP");
                        return true;
                    }
                }
            }
        }
        return true;
    }

    // ================================================================== tic et dessin

    /** M_Ticker : le crâne change d'image tous les 8 tics ; compte à rebours pour quitter. */
    public void ticker() {
        if (--skullAnimCounter <= 0) {
            whichSkull ^= 1;
            skullAnimCounter = 8;
        }
        if (quitTimer > 0 && --quitTimer == 0) host.quit();
    }

    /** M_Drawer. */
    public void draw(Screen s) {
        this.screen = s;
        if (message != null) {
            s.drawCenteredMessage(message);
            return;
        }
        if (!active) return;
        current.draw.run();
        int x = current.x, y = current.y;
        for (Item it : current.items) {
            if (!it.lump().isEmpty()) s.drawPatch(it.lump(), x, y);
            y += LINEHEIGHT;
        }
        s.drawPatch(SKULL[whichSkull], x + SKULLXOFF, current.y - 5 + itemOn * LINEHEIGHT);
    }

    /** M_DrawLoad, M_DrawSave : les six emplacements dans leur cadre, curseur « _ » pendant la saisie. */
    private void drawSaveLoad(String title) {
        Def d = loadDef;
        screen.drawPatch(title, 72, 28);
        for (int i = 0; i < SLOTS; i++) {
            drawSaveLoadBorder(d.x, d.y + LINEHEIGHT * i);
            screen.drawText(saveStrings[i] == null ? "" : saveStrings[i], d.x, d.y + LINEHEIGHT * i, 12);
        }
        if (saveStringEnter) {
            int w = screen.textWidth(saveStrings[saveSlot]);
            screen.drawText("_", d.x + w, d.y + LINEHEIGHT * saveSlot, 12);
        }
    }

    /** M_DrawSaveLoadBorder. */
    private void drawSaveLoadBorder(int x, int y) {
        screen.drawPatch("M_LSLEFT", x - 8, y + 7);
        for (int i = 0; i < 24; i++) {
            screen.drawPatch("M_LSCNTR", x, y + 7);
            x += 8;
        }
        screen.drawPatch("M_LSRGHT", x, y + 7);
    }

    private void drawOptions() {
        Def d = optionsDef;
        screen.drawPatch("M_OPTTTL", 108, 15);
        screen.drawPatch(settings.showMessages ? "M_MSGON" : "M_MSGOFF", d.x + 120, d.y + LINEHEIGHT * 1);
        screen.drawPatch(settings.hiRes ? "M_GDHIGH" : "M_GDLOW", d.x + 175, d.y + LINEHEIGHT * 2);
        drawThermo(d.x, d.y + LINEHEIGHT * 4, 10, settings.mouseSensitivity);
    }

    private void drawSound() {
        Def d = soundDef;
        screen.drawPatch("M_SVOL", 60, 38);
        drawThermo(d.x, d.y + LINEHEIGHT * 1, 16, settings.sfxVolume);
        drawThermo(d.x, d.y + LINEHEIGHT * 3, 16, settings.musicVolume);
    }

    /** M_DrawThermo. */
    private void drawThermo(int x, int y, int width, int dot) {
        int xx = x;
        screen.drawPatch("M_THERML", xx, y);
        xx += 8;
        for (int i = 0; i < width; i++) {
            screen.drawPatch("M_THERMM", xx, y);
            xx += 8;
        }
        screen.drawPatch("M_THERMR", xx, y);
        screen.drawPatch("M_THERMO", x + 8 + dot * 8, y);
    }
}

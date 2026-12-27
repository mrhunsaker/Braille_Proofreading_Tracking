/*
Copyright 2025 The ProofreadingTrack Authors

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
*/

package org.example.braille;

/*
Braille_Tactile_Checklist_App_Full.java

Java 21+ Swing application implementing a normalized SQLite schema for Projects -> Volumes -> Responses.
Features:
 - Full checklist prepopulated on first run (the entire checklist items provided by the user)
 - Projects and Volumes are linked; project title links to multiple volumes
 - GUI functions: New Project, Load Project, Add Volume (or ensure volume exists), Save Responses, Clear Form
 - Uses prepared statements and enables foreign keys
 - Requires sqlite-jdbc on classpath (org.xerial:sqlite-jdbc). Place the jar on classpath when compiling/running.

Compile & run example (Windows):
  javac -cp .;sqlite-jdbc-3.41.2.1.jar Braille_Tactile_Checklist_App_Full.java
  java  -cp .;sqlite-jdbc-3.41.2.1.jar Braille_Tactile_Checklist_App_Full

Notes:
 - The app stores one response row per checklist item per volume with status 'Acceptable' or 'Unacceptable' and optional notes.
 - Project titles are UNIQUE to simplify linking; you can modify to allow duplicates by removing the UNIQUE constraint.
*/

import java.awt.*;
import java.awt.event.*;
// FlatLaf classes will be available when dependency is present
// Avoid direct FlatLaf imports to prevent IDE incremental analysis errors; instantiate reflectively when needed.
import java.sql.*;
import java.util.*;
import javax.swing.*;
// TextAttribute no longer needed
import javax.swing.border.EmptyBorder;

/**
 * Swing application for proofreading embossed Braille documents with tactile graphics.
 * <p>
 * Features:
 * <ul>
 *   <li>SQLite-backed Projects → Volumes → Responses data model</li>
 *   <li>Pre-populated checklist organized into sections</li>
 *   <li>Accessible UI (focus traversal, screen-reader announcements, theming)</li>
 *   <li>Export Notes to a US Letter PDF using PDFBox</li>
 * </ul>
 * Usage:
 * <ol>
 *   <li>Create or load a project</li>
 *   <li>Add/ensure a volume</li>
 *   <li>Record checklist responses and per-item notes</li>
 *   <li>Save responses and optionally export the Notes as a PDF report</li>
 * </ol>
 */
public class Braille_Tactile_Checklist_App_Full {

    private static final String DB_URL = "jdbc:sqlite:checklist.db";
    private JFrame frame;
    private JTextField tfProjectTitle, tfTranscriber, tfProofreader, tfTotalVolumes, tfVolumeNumber;
    private JTextArea taNotes;
    private JLabel lblStatus;
    // Hidden label used to announce messages to screen readers by briefly moving keyboard focus to it
    private JLabel statusAnnouncer;

    private java.util.List<ChecklistRow> checklistRows = new ArrayList<>();
    private java.util.List<ChecklistItem> checklistItems = new ArrayList<>(); // id + desc
    private JTable checklistTable;
    private ChecklistTableModel checklistTableModel;

    // Buttons exposed as fields so we can add global key bindings
    private JButton btnNewProject, btnDownloadPdf, btnLoadProject, btnAddVolume;
    private JButton btnSaveResponses, btnClearForm, btnLoadLatest, btnExportNotes;

    private Integer currentProjectId = null;
    private Integer currentVolumeId = null;
    private Integer currentVolumeNumber = null;

    // Checklist organized into sections. Each section contains multiple checklist items.
    private static final class Section {

        final String title;
        final String[] items;

        Section(String title, String[] items) {
            this.title = title;
            this.items = items;
        }
    }

    private static final Section[] SECTIONS = new Section[] {
        new Section(
            "1. General Preparation",
            new String[] {
                "The final embossed copy matches the approved digital proof (e.g., BRF, PRN, or SVG-based master).",
                "The paper type and embossing quality (e.g., 90–100 lb Braille paper; dots are firm, rounded, not crushed).",
                "Proper registration (Braille and tactile graphics align; no overlap beyond margins).",
                "Correct page sequencing (correct pagination, facing-page layout if applicable).",
                "Page identifiers, titles, and tactile key placement are consistent throughout the document.",
            }
        ),
        new Section(
            "2. Braille Text Accuracy",
            new String[] {
                "Braille translation follows Unified English Braille (UEB) rules, including contractions and capitalization.",
                "Mathematical content uses Nemeth Code or UEB Technical, as appropriate.",
                "Nemeth within UEB Context",
                "UEB Technical Code",
                "Punctuation, symbols, and contractions are accurate and readable.",
                "Print and Braille correspondence (spelling, order, headings, and formatting).",
                "Line breaks and page breaks occur at logical, readable points.",
                "Indentation and list structures are consistent (e.g., itemized data, tables).",
                "Braille keys or legends correctly correspond to tactile graphic symbols and labels.",
            }
        ),
        new Section(
            "3. Tactile Graphics Quality",
            new String[] {
                "All tactile elements are cleanly embossed, not too faint or over-raised.",
                "Line thickness and texture differentiation meet tactile readability standards: Thin lines for minor details (≤ 0.5 mm); Thick lines for major boundaries (≈ 1 mm); Distinct textures or patterns for fill areas.",
                "Correct spacing between tactile elements is at least 1/8 inch (3 mm) for clear finger distinction.",
                "Tactile labels are placed logically, not crowding other tactile elements.",
                "Orientation indicators (e.g., compass rose, top-of-page marks) are included if needed.",
                "Tactile symbols match the key/legend exactly (shape, texture, and labeling).",
                "Braille labeling in graphics uses short forms and abbreviations as allowed, with consistent spacing.",
                "Tactile elements align with print representation, maintaining accurate proportions or schematic simplification.",
                "Cutaway or cross-section graphics use appropriate tactile conventions (different textures or broken lines).",
                "Tactile keys/legends appear before or on the same page as the corresponding graphic.",
            }
        ),
        new Section(
            "4. Spatial and Layout Consistency",
            new String[] {
                "Margins are consistent (minimum 1 inch left/right, 0.5 inch top/bottom).",
                "Braille text and tactile elements are not overlapping or excessively close.",
                "Reading order is intuitive (Braille → graphic → caption → next section).",
                "Orientation consistency across all graphics (e.g., north always at top, front view consistently represented).",
                "Page layout follows tactile flow standards (logical grouping of related information).",
            }
        ),
        new Section(
            "5. Graphic-Specific Content Checks",
            new String[] {
                "(Graphs) Axes are labeled and scaled properly.",
                "(Graphs) Data points, lines, and symbols are distinguishable by touch.",
                "(Graphs) Gridlines are light enough to not interfere with data reading.",
                "(Maps) Legend clearly defines all textures and symbols.",
                "(Maps) Land/water boundaries and elevation distinctions are tactilely clear.",
                "(Maps) Orientation and scale are clearly labeled.",
                "(Diagrams) Structural parts are labeled and distinct.",
                "(Diagrams) Flow diagrams have arrows with clear direction.",
                "(Diagrams) Labels do not obscure lines or parts of the image.",
            }
        ),
        new Section(
            "6. Readability and User Testing",
            new String[] {
                "Passed a finger-reading test by a qualified Braille reader (preferably a tactile graphics user).",
                "Graphic can be understood without print reference.",
                "Finger travel is natural (no dead zones or ambiguous paths).",
            }
        ),
        new Section(
            "7. Compliance and Documentation",
            new String[] {
                "Conformance to BANA Guidelines and Standards for Tactile Graphics (latest edition).",
                "Compliance with UEB formatting rules for combined Braille-text-and-graphic pages.",
                "Proofreading log complete, noting all corrections (Braille, tactile, layout).",
                "Saved an embossed sample copy marked as “Proofed and Approved” for reference.",
                "Document embosser settings, file version, and emboss date for traceability.",
            }
        ),
        new Section(
            "8. Interim Sign-Off",
            new String[] {
                "Braille errors identified",
                "Errors in tactile graphics identified",
                "Errors in layout and page identified",
                "Errors in metadata identified",
            }
        ),
        new Section(
            "9. Final Sign-Off",
            new String[] {
                "Braille errors corrected and verified.",
                "Tactile graphics tested and approved.",
                "Layout and page flow finalized.",
                "Metadata (title page, transcriber info, volume labels) verified.",
                "Proofreader and transcriber sign-off completed.",
            }
        ),
    };

    // SQL statements (prepared once)
    private static final String INSERT_PROJECT_SQL =
        "INSERT INTO projects(title, transcriber, proofreader, total_volumes) VALUES(?,?,?,?)";
    private static final String FIND_PROJECT_BY_TITLE_SQL = "SELECT project_id FROM projects WHERE title = ?";
    private static final String UPDATE_PROJECT_SQL =
        "UPDATE projects SET transcriber=?, proofreader=?, total_volumes=? WHERE project_id=?";
    private static final String INSERT_VOLUME_SQL = "INSERT INTO volumes(project_id, volume_number, notes) VALUES(?,?,?)";
    private static final String FIND_VOLUME_SQL = "SELECT volume_id FROM volumes WHERE project_id=? AND volume_number=?";
    private static final String UPDATE_VOLUME_SQL = "UPDATE volumes SET notes=? WHERE volume_id=?";
    private static final String INSERT_RESPONSE_SQL =
        "INSERT OR REPLACE INTO responses(volume_id, item_id, status, notes) VALUES(?,?,?,?)";

    /**
     * Application entry point. Initializes the Look and Feel and global UI font, then launches the main GUI.
     *
     * This method schedules GUI creation on the Swing Event Dispatch Thread (EDT).
     *
     * @param args command-line arguments (unused)
     */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            // Apply persisted theme or system default
            String theme = readSavedTheme();
            if (theme != null) applyTheme(theme);
            else try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {}

            // Set global UI font to JetBrains Mono 16pt if available via FlatLaf fonts, otherwise try system
            applyGlobalFont("JetBrains Mono", 16f);

            new Braille_Tactile_Checklist_App_Full().createAndShowGUI();
        });
    }

    private static void applyGlobalFont(String fontName, float sizePt) {
        try {
            // Try to load bundled font resource first
            Font f = null;
            try (
                java.io.InputStream in = Braille_Tactile_Checklist_App_Full.class.getResourceAsStream(
                    "/fonts/JetBrainsMono-Regular.ttf"
                )
            ) {
                if (in != null) {
                    Font reg = Font.createFont(Font.TRUETYPE_FONT, in);
                    GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(reg);
                    f = reg.deriveFont(Font.PLAIN, sizePt);
                }
            } catch (Exception ex) {
                // ignore and fall back
            }

            if (f == null) f = new Font(fontName, Font.PLAIN, Math.round(sizePt));
            java.util.Enumeration<Object> keys = UIManager.getDefaults().keys();
            java.util.List<Object> keyList = new java.util.ArrayList<>();
            while (keys.hasMoreElements()) keyList.add(keys.nextElement());
            for (Object k : keyList) {
                Object v = UIManager.get(k);
                if (v instanceof Font) UIManager.put(k, f);
            }
        } catch (Exception ex) {
            // ignore; leave defaults
        }
    }

    private static void applyAccessibleColorScheme() {
        // Base colors chosen for high contrast and color-blind friendliness (blue/amber neutral palette)
        Color bg = new Color(255, 255, 240); // very light warm background
        Color fg = new Color(10, 10, 10); // near black foreground
        Color accent = new Color(0, 102, 153); // strong blue accent
        Color alt = new Color(153, 102, 0); // amber/brown accent for contrast
        Color selection = new Color(255, 196, 0); // high-contrast selection (amber)

        UIManager.put("Panel.background", bg);
        UIManager.put("Label.foreground", fg);
        UIManager.put("Label.background", bg);
        UIManager.put("TextArea.background", Color.WHITE);
        UIManager.put("TextArea.foreground", fg);
        UIManager.put("TextField.background", Color.WHITE);
        UIManager.put("TextField.foreground", fg);
        UIManager.put("Button.background", accent);
        UIManager.put("Button.foreground", Color.WHITE);
        UIManager.put("ComboBox.background", Color.WHITE);
        UIManager.put("Table.background", Color.WHITE);
        UIManager.put("Table.foreground", fg);
        UIManager.put("Table.selectionBackground", selection);
        UIManager.put("Table.selectionForeground", Color.BLACK);
        UIManager.put("Menu.background", bg);
        UIManager.put("Menu.foreground", fg);
        UIManager.put("MenuItem.background", bg);
        UIManager.put("MenuItem.foreground", fg);
        UIManager.put("ScrollBar.thumb", alt);
        // For buttons when focused
        UIManager.put("Button.focus", alt.darker());
    }

    private static void applyTheme(String theme) {
        try {
            // Quick built-in choices
            if ("Flat Light".equals(theme)) {
                try {
                    Class<?> cls = Class.forName("com.formdev.flatlaf.FlatLightLaf");
                    javax.swing.LookAndFeel laf = (javax.swing.LookAndFeel) cls.getDeclaredConstructor().newInstance();
                    UIManager.setLookAndFeel(laf);
                } catch (Exception ex) {
                    UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
                }
                return;
            }
            if ("Flat Dark".equals(theme)) {
                try {
                    Class<?> cls = Class.forName("com.formdev.flatlaf.FlatDarkLaf");
                    javax.swing.LookAndFeel laf = (javax.swing.LookAndFeel) cls.getDeclaredConstructor().newInstance();
                    UIManager.setLookAndFeel(laf);
                } catch (Exception ex) {
                    UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
                }
                return;
            }
            if ("System".equals(theme)) {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
                return;
            }

            // For other themes, look up the fully-qualified class name and try multiple installation strategies.
            String clsName = THEME_CLASS_MAP.get(theme);
            if (clsName != null) {
                try {
                    Class<?> cls = Class.forName(clsName);
                    // If class is a LookAndFeel subclass, instantiate and set it
                    if (javax.swing.LookAndFeel.class.isAssignableFrom(cls)) {
                        javax.swing.LookAndFeel laf = (javax.swing.LookAndFeel) cls.getDeclaredConstructor().newInstance();
                        UIManager.setLookAndFeel(laf);
                        return;
                    }

                    // Try to call a public static install() method if present
                    try {
                        java.lang.reflect.Method m = cls.getMethod("install");
                        if (java.lang.reflect.Modifier.isStatic(m.getModifiers())) {
                            m.invoke(null);
                            // Many install() methods internally set the LookAndFeel; assume success
                            return;
                        }
                    } catch (NoSuchMethodException ignored) {}

                    // Finally, try to set by class name directly (some theme jars expose LAF class names)
                    try {
                        UIManager.setLookAndFeel(clsName);
                        return;
                    } catch (Exception ex) {
                        // fall through to fallback below
                    }
                } catch (ClassNotFoundException cnf) {
                    // theme class not present; fall through to fallback
                }
            }

            // fallback: system LAF
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ex) {
            // fallback to system LAF
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {}
        }
    }

    // Map of user-visible theme names to fully-qualified theme class names from flatlaf-intellij-themes
    private static final java.util.Map<String, String> THEME_CLASS_MAP = new java.util.LinkedHashMap<>() {
        {
            put("FlatArc", "com.formdev.flatlaf.intellijthemes.FlatArcIJTheme");
            put("FlatArc Orange", "com.formdev.flatlaf.intellijthemes.FlatArcOrangeIJTheme");
            put("FlatArc Dark", "com.formdev.flatlaf.intellijthemes.FlatArcDarkIJTheme");
            put("FlatArc Dark Orange", "com.formdev.flatlaf.intellijthemes.FlatArcDarkOrangeIJTheme");
            put("FlatCarbon", "com.formdev.flatlaf.intellijthemes.FlatCarbonIJTheme");
            put("FlatCobalt2", "com.formdev.flatlaf.intellijthemes.FlatCobalt2IJTheme");
            put("FlatCyanLight", "com.formdev.flatlaf.intellijthemes.FlatCyanLightIJTheme");
            put("FlatDarkFlat", "com.formdev.flatlaf.intellijthemes.FlatDarkFlatIJTheme");
            put("FlatDarkPurple", "com.formdev.flatlaf.intellijthemes.FlatDarkPurpleIJTheme");
            put("FlatDracula", "com.formdev.flatlaf.intellijthemes.FlatDraculaIJTheme");
            put("FlatGradianto Dark Fuchsia", "com.formdev.flatlaf.intellijthemes.FlatGradiantoDarkFuchsiaIJTheme");
            put("FlatGradianto Deep Ocean", "com.formdev.flatlaf.intellijthemes.FlatGradiantoDeepOceanIJTheme");
            put("FlatGradianto Midnight Blue", "com.formdev.flatlaf.intellijthemes.FlatGradiantoMidnightBlueIJTheme");
            put("FlatGradianto Nature Green", "com.formdev.flatlaf.intellijthemes.FlatGradiantoNatureGreenIJTheme");
            put("FlatGray", "com.formdev.flatlaf.intellijthemes.FlatGrayIJTheme");
            put("FlatGruvbox Dark Hard", "com.formdev.flatlaf.intellijthemes.FlatGruvboxDarkHardIJTheme");
            put("FlatGruvbox Dark Soft", "com.formdev.flatlaf.intellijthemes.FlatGruvboxDarkSoftIJTheme");
            put("FlatGruvbox Dark Medium", "com.formdev.flatlaf.intellijthemes.FlatGruvboxDarkMediumIJTheme");
            put("FlatHiberbee Dark", "com.formdev.flatlaf.intellijthemes.FlatHiberbeeDarkIJTheme");
            put("FlatHighContrast", "com.formdev.flatlaf.intellijthemes.FlatHighContrastIJTheme");
            put("FlatLightFlat", "com.formdev.flatlaf.intellijthemes.FlatLightFlatIJTheme");
            put("FlatMaterialDesignDark", "com.formdev.flatlaf.intellijthemes.FlatMaterialDesignDarkIJTheme");
            put("FlatMonocai", "com.formdev.flatlaf.intellijthemes.FlatMonocaiIJTheme");
            put("FlatMonokaiPro", "com.formdev.flatlaf.intellijthemes.FlatMonokaiProIJTheme");
            put("FlatNord", "com.formdev.flatlaf.intellijthemes.FlatNordIJTheme");
            put("FlatOneDark", "com.formdev.flatlaf.intellijthemes.FlatOneDarkIJTheme");
            put("FlatSolarized Dark", "com.formdev.flatlaf.intellijthemes.FlatSolarizedDarkIJTheme");
            put("FlatSolarized Light", "com.formdev.flatlaf.intellijthemes.FlatSolarizedLightIJTheme");
            put("FlatSpacegray", "com.formdev.flatlaf.intellijthemes.FlatSpacegrayIJTheme");
            put("FlatVuesion", "com.formdev.flatlaf.intellijthemes.FlatVuesionIJTheme");
            put("FlatXcodeDark", "com.formdev.flatlaf.intellijthemes.FlatXcodeDarkIJTheme");
            // materialthemeuilite variants (names match classes present in the jar)
            put("MT Atom One Light", "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatAtomOneLightIJTheme");
            put("MT Atom One Dark", "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatAtomOneDarkIJTheme");
            put(
                "MT Atom One Light Contrast",
                "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatAtomOneLightContrastIJTheme"
            );
            put(
                "MT Atom One Dark Contrast",
                "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatAtomOneDarkContrastIJTheme"
            );
            put("MT Dracula", "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatDraculaIJTheme");
            put("MT GitHub", "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatGitHubIJTheme");
            put("MT GitHub Dark", "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatGitHubDarkIJTheme");
            put("MT Monokai Pro", "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatMonokaiProIJTheme");
            put("MT Moonlight", "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatMoonlightIJTheme");
            put("MT Night Owl", "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatNightOwlIJTheme");
            put(
                "MT Material Deep Ocean",
                "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatMaterialDeepOceanIJTheme"
            );
            put("MT Material Oceanic", "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatMaterialOceanicIJTheme");
            put("MT Material Darker", "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatMaterialDarkerIJTheme");
            put("MT Material Lighter", "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatMaterialLighterIJTheme");
            put("MT Material Palenight", "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatMaterialPalenightIJTheme");
            put("MT Solarized Dark", "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatSolarizedDarkIJTheme");
            put("MT Solarized Light", "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatSolarizedLightIJTheme");
            put("MT Light Owl", "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatLightOwlIJTheme");
        }
    };

    // Persist theme selection in user home properties file
    private static final String PREF_FILE =
        System.getProperty("user.home") + System.getProperty("file.separator") + ".braille-checklist.properties";
    private static final String THEME_KEY = "theme";

    private static void saveTheme(String theme) {
        try (java.io.OutputStream out = new java.io.FileOutputStream(PREF_FILE)) {
            java.util.Properties p = new java.util.Properties();
            p.setProperty(THEME_KEY, theme == null ? "" : theme);
            p.store(out, "Braille Checklist Preferences");
        } catch (Exception ignored) {}
    }

    private static String readSavedTheme() {
        try (java.io.InputStream in = new java.io.FileInputStream(PREF_FILE)) {
            java.util.Properties p = new java.util.Properties();
            p.load(in);
            String t = p.getProperty(THEME_KEY);
            return (t == null || t.isBlank()) ? null : t;
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * Builds and shows the main application window, including:
     * <ul>
     *   <li>Menu bar (File, View/Theme, Accessibility)</li>
     *   <li>Top project/volume controls</li>
     *   <li>Checklist table (items, status, per-item notes)</li>
     *   <li>Bottom Notes area and action buttons</li>
     * </ul>
     * Also configures global key bindings and an accessible focus traversal policy.
     */
    private void createAndShowGUI() {
        frame = new JFrame("Proofreading Checklist — Embossed Braille with Tactile Graphics (Full)");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(1000, 900);
        frame.setLocationRelativeTo(null);
        // Start maximized (not fullscreen)
        frame.setExtendedState(frame.getExtendedState() | Frame.MAXIMIZED_BOTH);

        // Menu bar with File->Exit and View->Theme
        var menuBar = new JMenuBar();
        var fileMenu = new JMenu("File");
        var exitItem = new JMenuItem("Exit");
        exitItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_Q, InputEvent.CTRL_DOWN_MASK));
        exitItem.addActionListener(e -> {
            frame.dispose();
            System.exit(0);
        });
        fileMenu.add(exitItem);

        var viewMenu = new JMenu("View");
        var themeMenu = new JMenu("Theme");
        // Core options
        var sysTheme = new JMenuItem("System");
        var flatLight = new JMenuItem("Flat Light");
        var flatDark = new JMenuItem("Flat Dark");
        // Add accelerators to common actions (also mapped to buttons)
        JMenuItem saveItem = new JMenuItem("Save Responses");
        saveItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_S, InputEvent.CTRL_DOWN_MASK));
        saveItem.addActionListener(e -> onSaveResponses());
        fileMenu.add(saveItem);
        sysTheme.addActionListener(e -> {
            applyTheme("System");
            saveTheme("System");
            SwingUtilities.updateComponentTreeUI(frame);
        });
        flatLight.addActionListener(e -> {
            applyTheme("Flat Light");
            saveTheme("Flat Light");
            SwingUtilities.updateComponentTreeUI(frame);
        });
        flatDark.addActionListener(e -> {
            applyTheme("Flat Dark");
            saveTheme("Flat Dark");
            SwingUtilities.updateComponentTreeUI(frame);
        });
        themeMenu.add(sysTheme);
        themeMenu.add(flatLight);
        themeMenu.add(flatDark);
        // Add project/volume shortcuts in File menu
        JMenuItem newProjItem = new JMenuItem("New Project");
        newProjItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_N, InputEvent.CTRL_DOWN_MASK));
        newProjItem.addActionListener(e -> onNewProject());
        fileMenu.add(newProjItem);
        JMenuItem loadProjItem = new JMenuItem("Load Project");
        loadProjItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_L, InputEvent.CTRL_DOWN_MASK));
        loadProjItem.addActionListener(e -> onLoadProject());
        fileMenu.add(loadProjItem);
        JMenuItem addVolItem = new JMenuItem("Add/Ensure Volume");
        addVolItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_V, InputEvent.CTRL_DOWN_MASK));
        addVolItem.addActionListener(e -> onAddVolume());
        fileMenu.add(addVolItem);

        themeMenu.addSeparator();
        // Add the extensive IntelliJ-style themes from THEME_CLASS_MAP
        for (String displayName : THEME_CLASS_MAP.keySet()) {
            JMenuItem mi = new JMenuItem(displayName);
            mi.addActionListener(e -> {
                applyTheme(displayName);
                saveTheme(displayName);
                SwingUtilities.updateComponentTreeUI(frame);
            });
            themeMenu.add(mi);
        }
        viewMenu.add(themeMenu);

        var accessibilityMenu = new JMenu("Accessibility");
        var runTestItem = new JMenuItem("Run Accessibility Test");
        runTestItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_A, InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK));
        runTestItem.addActionListener(e -> runAccessibilityTest());
        accessibilityMenu.add(runTestItem);
        menuBar.add(accessibilityMenu);

        menuBar.add(fileMenu);
        menuBar.add(viewMenu);
        frame.setJMenuBar(menuBar);

        // Global key bindings (save, quit)
        JRootPane rootPane = frame.getRootPane();
        InputMap im = rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap am = rootPane.getActionMap();
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_S, InputEvent.CTRL_DOWN_MASK), "saveResponses");
        am.put(
            "saveResponses",
            new AbstractAction() {
                public void actionPerformed(ActionEvent e) {
                    onSaveResponses();
                }
            }
        );
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_Q, InputEvent.CTRL_DOWN_MASK), "quitApp");
        am.put(
            "quitApp",
            new AbstractAction() {
                public void actionPerformed(ActionEvent e) {
                    frame.dispose();
                    System.exit(0);
                }
            }
        );
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_N, InputEvent.CTRL_DOWN_MASK), "newProject");
        am.put(
            "newProject",
            new AbstractAction() {
                public void actionPerformed(ActionEvent e) {
                    onNewProject();
                }
            }
        );
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_L, InputEvent.CTRL_DOWN_MASK), "loadProject");
        am.put(
            "loadProject",
            new AbstractAction() {
                public void actionPerformed(ActionEvent e) {
                    onLoadProject();
                }
            }
        );
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_V, InputEvent.CTRL_DOWN_MASK), "addVolume");
        am.put(
            "addVolume",
            new AbstractAction() {
                public void actionPerformed(ActionEvent e) {
                    onAddVolume();
                }
            }
        );

        // Ensure reasonable tab traversal order — build a custom traversal policy that starts at Project Title
        frame.setFocusTraversalPolicy(
            new FocusTraversalPolicy() {
                private java.util.List<Component> order = null;

                private void initOrder() {
                    if (order != null) return;
                    order = new java.util.ArrayList<>();
                    // Top fields in the expected order
                    order.add(tfProjectTitle);
                    order.add(tfTranscriber);
                    order.add(tfProofreader);
                    order.add(tfTotalVolumes);
                    order.add(tfVolumeNumber);
                    // Top buttons
                    order.add(btnDownloadPdf);
                    order.add(btnNewProject);
                    order.add(btnLoadProject);
                    order.add(btnAddVolume);
                    // Checklist table (focus will land on table itself)
                    order.add(checklistTable);
                    // Notes area and bottom buttons
                    order.add(taNotes);
                    order.add(btnLoadLatest);
                    order.add(btnClearForm);
                    order.add(btnExportNotes);
                    order.add(btnSaveResponses);
                }

                private Component findNext(Component comp, boolean forward) {
                    initOrder();
                    int idx = order.indexOf(comp);
                    if (idx == -1) {
                        // if comp not found, try to map common containers
                        if (comp == null) return order.isEmpty() ? null : order.get(0);
                        // find first ancestor that is in list
                        for (Component c = comp; c != null; c = c.getParent()) {
                            int i = order.indexOf(c);
                            if (i != -1) {
                                idx = i;
                                break;
                            }
                        }
                    }
                    if (idx == -1) return order.isEmpty() ? null : order.get(0);
                    int next = forward ? (idx + 1) % order.size() : (idx - 1 + order.size()) % order.size();
                    return order.get(next);
                }

                @Override
                public Component getComponentAfter(Container aContainer, Component aComponent) {
                    return findNext(aComponent, true);
                }

                @Override
                public Component getComponentBefore(Container aContainer, Component aComponent) {
                    return findNext(aComponent, false);
                }

                @Override
                public Component getFirstComponent(Container aContainer) {
                    initOrder();
                    return order.isEmpty() ? null : order.get(0);
                }

                @Override
                public Component getLastComponent(Container aContainer) {
                    initOrder();
                    return order.isEmpty() ? null : order.get(order.size() - 1);
                }

                @Override
                public Component getDefaultComponent(Container aContainer) {
                    initOrder();
                    return order.isEmpty() ? null : order.get(0);
                }
            }
        );

        var root = new JPanel(new BorderLayout(8, 8));
        root.setBorder(new EmptyBorder(10, 10, 10, 10));

        root.add(buildTopPanel(), BorderLayout.NORTH);
        root.add(buildChecklistPanel(), BorderLayout.CENTER);
        root.add(buildBottomPanel(), BorderLayout.SOUTH);

        frame.setContentPane(root);
        frame.setVisible(true);

        // Request initial focus on Project Title after the frame is shown
        SwingUtilities.invokeLater(() -> {
            try {
                if (tfProjectTitle != null) tfProjectTitle.requestFocusInWindow();
            } catch (Exception ignored) {}
        });

        ensureDatabaseAndLoadItems();
    }

    /**
     * Builds the top control panel containing Project and Volume metadata fields,
     * and action buttons for starting a new project, loading a project, and ensuring/adding a volume.
     *
     * Fields:
     * - Project Title
     * - Transcriber
     * - Proofreader
     * - Total Volumes
     * - Volume Number
     *
     * Buttons:
     * - Download PDF checklist
     * - New Project
     * - Load Project
     * - Add / Ensure Volume
     *
     * @return a JPanel populated with labeled inputs and related action buttons
     */
    private JPanel buildTopPanel() {
        var panel = new JPanel(new BorderLayout());
        var grid = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 6, 4, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        tfProjectTitle = new JTextField();
        tfTranscriber = new JTextField();
        tfProofreader = new JTextField();
        tfTotalVolumes = new JTextField();
        tfVolumeNumber = new JTextField();

        int y = 0;
        addLabeledField(grid, "Project Title:", tfProjectTitle, gbc, y++);
        addLabeledField(grid, "Transcriber:", tfTranscriber, gbc, y++);
        addLabeledField(grid, "Proofreader:", tfProofreader, gbc, y++);
        addLabeledField(grid, "Total Volumes:", tfTotalVolumes, gbc, y++);
        addLabeledField(grid, "Volume Number:", tfVolumeNumber, gbc, y++);

        panel.add(grid, BorderLayout.CENTER);

        var btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        btnNewProject = new JButton("New Project");
        btnDownloadPdf = new JButton("Download PDF checklist");
        btnLoadProject = new JButton("Load Project");
        btnAddVolume = new JButton("Add / Ensure Volume");

        // Accessibility: set accessible names/descriptions
        btnDownloadPdf.getAccessibleContext().setAccessibleName("Download PDF checklist");
        btnDownloadPdf.getAccessibleContext().setAccessibleDescription("Save bundled proofreading checklist PDF to a file");
        btnNewProject.getAccessibleContext().setAccessibleName("New Project");
        btnLoadProject.getAccessibleContext().setAccessibleName("Load Project");
        btnAddVolume.getAccessibleContext().setAccessibleName("Add or Ensure Volume");

        // Place Download PDF to the left of New Project as requested
        btnDownloadPdf.addActionListener(e -> downloadPdfChecklist());
        btnNewProject.addActionListener(e -> onNewProject());
        btnLoadProject.addActionListener(e -> onLoadProject());
        btnAddVolume.addActionListener(e -> onAddVolume());

        btnPanel.add(btnDownloadPdf);
        btnPanel.add(btnNewProject);
        btnPanel.add(btnLoadProject);
        btnPanel.add(btnAddVolume);

        panel.add(btnPanel, BorderLayout.SOUTH);
        panel.add(new JSeparator(SwingConstants.HORIZONTAL), BorderLayout.NORTH);

        return panel;
    }

    /**
     * Adds a label and field pair to the provided container using a standardized GridBagLayout format.
     * The label is associated to the field via {@link javax.swing.JLabel#setLabelFor(java.awt.Component)} and
     * accessibility name metadata is applied to help screen readers announce the control.
     *
     * @param container the GridBagLayout container
     * @param label the label text to render to the left of the field
     * @param field the Swing component (e.g., JTextField) to be placed next to the label
     * @param gbc the GridBagConstraints template, modified per row
     * @param row the row index in the GridBagLayout
     */
    private void addLabeledField(JPanel container, String label, JComponent field, GridBagConstraints gbc, int row) {
        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.weightx = 0.0;
        gbc.gridwidth = 1;
        JLabel lbl = new JLabel(label);
        lbl.setLabelFor(field);
        lbl.getAccessibleContext().setAccessibleName(label + " label");
        container.add(lbl, gbc);
        gbc.gridx = 1;
        gbc.gridy = row;
        gbc.weightx = 1.0;
        gbc.gridwidth = GridBagConstraints.REMAINDER;
        // Set accessible name for the field so screen readers announce it when focused
        try {
            field.getAccessibleContext().setAccessibleName(label);
        } catch (Exception ignored) {}
        container.add(field, gbc);
    }

    /**
     * Builds the central checklist panel containing:
     * <ul>
     *   <li>A table-like component with three columns: Item (wrapped text), Status (radio buttons), Notes (per-item)</li>
     *   <li>Renderers/editors for wrapped text and multi-line editable notes</li>
     *   <li>Keyboard shortcuts for toggling status and entering note editing</li>
     * </ul>
     * The checklist items are generated from {@code SECTIONS} and then mapped to database IDs for persistence.
     * Row heights are dynamically recalculated to fit wrapped content. The model changes trigger
     * automatic rebuilding of the bottom Notes area from per-item notes.
     *
     * @return a scrollable pane containing the checklist table
     */
    private JScrollPane buildChecklistPanel() {
        // We'll render the checklist in a JTable-like component with two columns:
        // column 0 = wrapped text, column 1 = controls (radio buttons). This allows fixed column widths.
        // Build the checklistRows data (keeps internal index for logic).
        checklistRows.clear();
        int globalIndex = 1;
        for (Section s : SECTIONS) {
            // Add a non-selectable heading row for the section title
            checklistRows.add(new ChecklistRow(true, s.title));
            for (int p = 0; p < s.items.length; p++) {
                checklistRows.add(new ChecklistRow(globalIndex++, s.items[p]));
            }
        }

        var model = new ChecklistTableModel();
        checklistTableModel = model;
        var table = new JTable(model) {
            // Ensure tooltip shows full text when truncated
            @Override
            public String getToolTipText(java.awt.event.MouseEvent e) {
                java.awt.Point p = e.getPoint();
                int row = rowAtPoint(p);
                int col = columnAtPoint(p);
                if (row >= 0 && col == 0) return (String) model.getValueAt(row, col);
                return super.getToolTipText(e);
            }
        };

        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setShowGrid(false);
        // reduce vertical gap between rows
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setRowSelectionAllowed(true);
        table.setCellSelectionEnabled(true);
        table.setFocusable(true);
        table.setSurrendersFocusOnKeystroke(true);

        // Renderers / editors
        table.getColumnModel().getColumn(0).setCellRenderer(new TextAreaRenderer());
        table.getColumnModel().getColumn(1).setCellRenderer(new RadioPanelRenderer());
        table.getColumnModel().getColumn(1).setCellEditor(new RadioPanelEditor());
        // Notes column
        table.getColumnModel().getColumn(2).setCellRenderer(new TextAreaRenderer());
        table.getColumnModel().getColumn(2).setCellEditor(new TextAreaEditor());

        // Column widths: first column approx 72 chars, second column fixed for controls (~220px)
        int charWidth = table.getFontMetrics(table.getFont()).charWidth('m');
        int col0Width = Math.max(300, charWidth * 72);
        int col1Width = Math.max(180, charWidth * 28);
        int col2Width = Math.max(220, charWidth * 30);
        table.getColumnModel().getColumn(0).setPreferredWidth(col0Width);
        table.getColumnModel().getColumn(1).setPreferredWidth(col1Width);
        table.getColumnModel().getColumn(1).setMaxWidth(col1Width);
        table.getColumnModel().getColumn(2).setPreferredWidth(col2Width);

        // Adjust each row height to fit wrapped text (minimal padding)
        recalcRowHeights(table);
        checklistTable = table;

        // Key bindings for table: Space toggles Acceptable/Unacceptable; Enter starts editing Notes
        InputMap tim = table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
        ActionMap tam = table.getActionMap();
        tim.put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "toggleStatus");
        tam.put(
            "toggleStatus",
            new AbstractAction() {
                public void actionPerformed(ActionEvent e) {
                    int row = table.getSelectedRow();
                    int col = table.getSelectedColumn();
                    if (row >= 0 && col == 1) {
                        Object v = model.getValueAt(row, 1);
                        int cur = (v instanceof Number) ? ((Number) v).intValue() : 0;
                        int next = (cur == 1) ? 2 : 1;
                        model.setValueAt(Integer.valueOf(next), row, 1);
                    }
                }
            }
        );
        tim.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "startEdit");
        tam.put(
            "startEdit",
            new AbstractAction() {
                public void actionPerformed(ActionEvent e) {
                    int row = table.getSelectedRow();
                    int col = table.getSelectedColumn();
                    if (row >= 0) {
                        if (col == 2) table.editCellAt(row, col);
                        else table.editCellAt(row, 2);
                        Component editor = table.getEditorComponent();
                        if (editor != null) editor.requestFocusInWindow();
                    }
                }
            }
        );
        // Allow users to leave the table and reach the Notes / bottom buttons via keyboard
        // Ctrl+Tab -> move focus to next component (e.g., Notes)
        tim.put(KeyStroke.getKeyStroke(KeyEvent.VK_TAB, InputEvent.CTRL_DOWN_MASK), "focusNextArea");
        tam.put(
            "focusNextArea",
            new AbstractAction() {
                public void actionPerformed(ActionEvent e) {
                    Component c = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
                    if (c != null) c.transferFocus();
                }
            }
        );
        // Ctrl+Shift+Tab -> move focus to previous component
        tim.put(
            KeyStroke.getKeyStroke(KeyEvent.VK_TAB, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK),
            "focusPrevArea"
        );
        tam.put(
            "focusPrevArea",
            new AbstractAction() {
                public void actionPerformed(ActionEvent e) {
                    Component c = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
                    if (c != null) c.transferFocusBackward();
                }
            }
        );
        // F6 as an extra common key to move to next area
        tim.put(KeyStroke.getKeyStroke(KeyEvent.VK_F6, 0), "focusNextAreaF6");
        tam.put(
            "focusNextAreaF6",
            new AbstractAction() {
                public void actionPerformed(ActionEvent e) {
                    Component c = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
                    if (c != null) c.transferFocus();
                }
            }
        );
        checklistTable.getAccessibleContext().setAccessibleName("Checklist Table");
        checklistTable
            .getAccessibleContext()
            .setAccessibleDescription("List of checklist items with status and per-item notes");
        // Add column header accessible descriptions (ARIA-like)
        javax.swing.table.TableColumnModel tcm = checklistTable.getColumnModel();
        if (tcm.getColumnCount() >= 3) {
            tcm.getColumn(0).setHeaderValue("Item");
            tcm.getColumn(0).getHeaderValue();
            // Accessible description via header renderer component
            checklistTable.getColumnModel().getColumn(0).setHeaderValue("Item (description text)");
            checklistTable.getColumnModel().getColumn(1).setHeaderValue("Status (Acceptable / Unacceptable)");
            checklistTable.getColumnModel().getColumn(2).setHeaderValue("Notes (per-item editable notes)");
        }

        var sp = new JScrollPane(table);
        sp.getVerticalScrollBar().setUnitIncrement(16);

        // Recompute row heights dynamically when the table or its viewport is resized
        table.addComponentListener(
            new java.awt.event.ComponentAdapter() {
                @Override
                public void componentResized(java.awt.event.ComponentEvent e) {
                    recalcRowHeights(table);
                }
            }
        );
        sp
            .getViewport()
            .addComponentListener(
                new java.awt.event.ComponentAdapter() {
                    @Override
                    public void componentResized(java.awt.event.ComponentEvent e) {
                        recalcRowHeights(table);
                    }
                }
            );

        // Update concatenated notes whenever the model changes (e.g., per-item notes edited)
        model.addTableModelListener(e -> updateConcatenatedNotes());

        return sp;
    }

    // Recalculate each row's height based on the wrapped text renderer's preferred height.
    /**
     * Recalculates and applies the preferred height for each table row based on the
     * wrapped text renderers for the Item and Notes columns. Adds a small extra spacing
     * to improve readability and maintains a minimum height that scales with font metrics.
     *
     * @param table the checklist table whose rows should be resized for wrapped content
     */
    private void recalcRowHeights(JTable table) {
        var model = table.getModel();
        for (int r = 0; r < model.getRowCount(); r++) {
            Component comp0 = table
                .getCellRenderer(r, 0)
                .getTableCellRendererComponent(table, model.getValueAt(r, 0), false, false, r, 0);
            Component comp2 = table
                .getCellRenderer(r, 2)
                .getTableCellRendererComponent(table, model.getValueAt(r, 2), false, false, r, 2);
            int col0Width = table.getColumnModel().getColumn(0).getWidth();
            int col2Width = table.getColumnModel().getColumn(2).getWidth();
            comp0.setSize(new Dimension(col0Width, Short.MAX_VALUE));
            comp2.setSize(new Dimension(col2Width, Short.MAX_VALUE));
            int h0 = comp0.getPreferredSize().height;
            int h2 = comp2.getPreferredSize().height;
            int lineHeight = table.getFontMetrics(table.getFont()).getHeight();
            // Add one extra line height as spacing between rows
            int h = Math.max(h0, h2) + 2 + lineHeight;
            table.setRowHeight(r, Math.max(20 + lineHeight, h));
        }
    }

    // Table model and renderers/editors for the checklist table
    /**
     * Table model for the checklist, providing three columns:
     * <ul>
     *   <li>Item (String): item number and description (non-editable for headings)</li>
     *   <li>Status (Integer): 0 = none, 1 = Acceptable, 2 = Unacceptable</li>
     *   <li>Notes (String): per-item notes (editable for non-heading rows)</li>
     * </ul>
     * The model works with {@link ChecklistRow} entries (including section headings) and
     * fires appropriate table update events when values change. It also triggers the
     * bottom Notes area to rebuild when per-item notes change.
     */
    private class ChecklistTableModel extends javax.swing.table.AbstractTableModel {

        private final String[] cols = new String[] { "Item", "Status", "Notes" };

        @Override
        public int getRowCount() {
            return checklistRows.size();
        }

        @Override
        public int getColumnCount() {
            return cols.length;
        }

        @Override
        public String getColumnName(int c) {
            return cols[c];
        }

        @Override
        public Class<?> getColumnClass(int c) {
            return c == 0 ? String.class : (c == 1 ? Integer.class : String.class);
        }

        @Override
        public boolean isCellEditable(int row, int col) {
            // Heading rows are not editable for any column
            if (isRowHeading(row)) return false;
            return col == 1 || col == 2;
        }

        @Override
        public Object getValueAt(int row, int col) {
            ChecklistRow r = checklistRows.get(row);
            if (col == 0) {
                if (r.isHeading()) return r.getText();
                return r.getIndex() + ". " + r.getText();
            }
            if (col == 2) return r.getPerItemNote() == null ? "" : r.getPerItemNote();
            // col 1: 0 = none, 1 = Acceptable, 2 = Unacceptable
            if (r.isAcceptable()) return Integer.valueOf(1);
            if (r.isUnacceptable()) return Integer.valueOf(2);
            return Integer.valueOf(0);
        }

        @Override
        public void setValueAt(Object aValue, int row, int col) {
            ChecklistRow r = checklistRows.get(row);
            if (r.isHeading()) return; // non-editable heading rows
            if (col == 1) {
                int v = (aValue instanceof Number) ? ((Number) aValue).intValue() : 0;
                if (v == 1) r.setAcceptable();
                else if (v == 2) r.setUnacceptable();
                else r.clearSelection();
                fireTableCellUpdated(row, col);
            } else if (col == 2) {
                String s = (aValue == null) ? "" : aValue.toString();
                r.setPerItemNote(s);
                fireTableCellUpdated(row, col);
                // Update concatenated notes area
                updateConcatenatedNotes();
            }
        }

        // Helper used by renderers to know which rows are headings
        public boolean isRowHeading(int row) {
            if (row < 0 || row >= checklistRows.size()) return false;
            return checklistRows.get(row).isHeading();
        }
    }

    // Editor for multi-line notes in the table
    /**
     * Cell editor providing a wrapped, multi-line text area for per-item notes (third column).
     * Starts editing with focus placed in the text area for quick typing. Returns the current
     * text content upon commit.
     */
    private class TextAreaEditor extends AbstractCellEditor implements javax.swing.table.TableCellEditor {

        private final JTextArea ta;
        private final JScrollPane sp;

        public TextAreaEditor() {
            ta = new JTextArea();
            ta.setLineWrap(true);
            ta.setWrapStyleWord(true);
            sp = new JScrollPane(ta);
            sp.setBorder(null);
        }

        @Override
        public Object getCellEditorValue() {
            return ta.getText();
        }

        @Override
        public Component getTableCellEditorComponent(JTable table, Object value, boolean isSelected, int row, int column) {
            ta.setText(value == null ? "" : value.toString());
            SwingUtilities.invokeLater(() -> ta.requestFocusInWindow());
            return sp;
        }
    }

    /**
     * Cell renderer using a wrapped, read-only {@link JTextArea} to display the Item and Notes columns.
     * Section heading rows are rendered with a larger bold font and panel background; regular rows use
     * the standard text area font and background.
     */
    private static class TextAreaRenderer extends JTextArea implements javax.swing.table.TableCellRenderer {

        TextAreaRenderer() {
            setLineWrap(true);
            setWrapStyleWord(true);
            setOpaque(false);
            setEditable(false);
            setBorder(null);
        }

        @Override
        public Component getTableCellRendererComponent(
            JTable table,
            Object value,
            boolean isSelected,
            boolean hasFocus,
            int row,
            int column
        ) {
            setText(value == null ? "" : value.toString());
            // If this row is a heading, style it
            if (table.getModel() instanceof ChecklistTableModel) {
                ChecklistTableModel m = (ChecklistTableModel) table.getModel();
                if (m.isRowHeading(row)) {
                    // Use 18pt and bold for heading visibility (no underline)
                    setFont(getFont().deriveFont(Font.BOLD, 18f));
                    setOpaque(true);
                    setBackground(UIManager.getColor("Panel.background"));
                    setForeground(UIManager.getColor("Label.foreground"));
                } else {
                    setFont(getFont().deriveFont(Font.PLAIN, 16f));
                    setOpaque(false);
                    setBackground(UIManager.getColor("TextArea.background"));
                }
            }
            // adjust width to column width to compute preferred height
            setSize(table.getColumnModel().getColumn(column).getWidth(), Short.MAX_VALUE);
            return this;
        }
    }

    // Copy bundled PDF resource to a user-selected destination
    /**
     * Saves a bundled reference PDF (“Proofreading Checklist Embossed Braille with Tactile Graphics.pdf”)
     * to a user-selected destination using a file chooser.
     * <p>
     * This is a convenience action to provide the static checklist document.
     * </p>
     */
    /**
     * Opens a file chooser and copies a bundled static PDF checklist resource to the selected location.
     * If the resource cannot be found or saving fails, a user-friendly error dialog is shown.
     */
    private void downloadPdfChecklist() {
        // Resource path inside the jar
        final String resourcePath = "/pdf/Proofreading Checklist Embossed Braille with Tactile Graphics.pdf";
        java.io.InputStream in = Braille_Tactile_Checklist_App_Full.class.getResourceAsStream(resourcePath);
        if (in == null) {
            JOptionPane.showMessageDialog(
                frame,
                "Bundled PDF not found in resources (" + resourcePath + ").",
                "Error",
                JOptionPane.ERROR_MESSAGE
            );
            return;
        }

        // Ask user where to save
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Save PDF checklist");
        fc.setSelectedFile(new java.io.File("Proofreading Checklist Embossed Braille with Tactile Graphics.pdf"));
        int res = fc.showSaveDialog(frame);
        if (res != JFileChooser.APPROVE_OPTION) return;
        java.io.File dest = fc.getSelectedFile();

        try (java.io.OutputStream out = new java.io.FileOutputStream(dest)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
        } catch (Exception ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(frame, "Failed to save PDF: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        JOptionPane.showMessageDialog(frame, "PDF saved to: " + dest.getAbsolutePath());
    }

    /**
     * Accessibility test harness: step through visible focusable components, requesting focus briefly
     * to record the effective focus order and accessible names. Displays a scrollable dialog with
     * the collected results so visual and screen reader focus behavior can be inspected.
     */
    /**
     * Exports the current Notes content to a PDF file on US Letter paper.
     * <p>
     * The exported PDF includes a header (title, project, date, transcriber, proofreader)
     * and the Notes content as plain text with word wrapping and 1-inch margins. The default file
     * name is derived from the Project Title and the current date (YYYYMMDD).
     * </p>
     * Uses Apache PDFBox to generate the PDF. Attempts to embed JetBrains Mono when available.
     */
    private void onExportNotesToPdf() {
        String notes = taNotes != null ? taNotes.getText() : "";
        String projectTitle = tfProjectTitle != null ? tfProjectTitle.getText() : "";
        if (projectTitle == null || projectTitle.isBlank()) projectTitle = "Project";
        String safeProject = projectTitle.replaceAll("[\\\\/:*?\"<>|]+", "_").trim();
        String date = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE); // YYYYMMDD
        String defaultName = safeProject + " " + date + " Report.pdf";

        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Export Notes to PDF");
        fc.setSelectedFile(new java.io.File(defaultName));
        int res = fc.showSaveDialog(frame);
        if (res != JFileChooser.APPROVE_OPTION) return;
        java.io.File dest = fc.getSelectedFile();

        try (org.apache.pdfbox.pdmodel.PDDocument doc = new org.apache.pdfbox.pdmodel.PDDocument()) {
            org.apache.pdfbox.pdmodel.PDPage page = new org.apache.pdfbox.pdmodel.PDPage(
                org.apache.pdfbox.pdmodel.common.PDRectangle.LETTER
            );
            doc.addPage(page);

            float margin = 72f; // 1 inch
            float fontSize = 12f;
            float leading = 14.5f;
            float width = page.getMediaBox().getWidth() - 2 * margin;
            float xStart = margin;
            float y = page.getMediaBox().getHeight() - margin;

            org.apache.pdfbox.pdmodel.font.PDFont font;
            try (
                java.io.InputStream fontStream = Braille_Tactile_Checklist_App_Full.class.getResourceAsStream(
                    "/fonts/JetBrainsMono-Regular.ttf"
                )
            ) {
                if (fontStream != null) {
                    font = org.apache.pdfbox.pdmodel.font.PDType0Font.load(doc, fontStream, true);
                } else {
                    font = org.apache.pdfbox.pdmodel.font.PDType1Font.HELVETICA;
                }
            }

            org.apache.pdfbox.pdmodel.PDPageContentStream cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, page);
            try {
                cs.beginText();
                cs.setFont(font, fontSize);
                cs.newLineAtOffset(xStart, y);

                // Header: Title first (14pt), then Project, Date, Transcriber, Proofreader
                String headerProject = "Project: " + (projectTitle == null ? "" : projectTitle.trim());
                String headerDate = "Date: " + date;
                String headerTranscriber = "Transcriber: " + (tfTranscriber == null ? "" : tfTranscriber.getText().trim());
                String headerProofreader = "Proofreader: " + (tfProofreader == null ? "" : tfProofreader.getText().trim());
                String headerTitle = "Proofreading Checklist Report";

                // Title line at 14pt
                cs.setFont(font, 14f);
                cs.showText(headerTitle);
                if (y - leading < margin) {
                    cs.endText();
                    cs.close();
                    page = new org.apache.pdfbox.pdmodel.PDPage(org.apache.pdfbox.pdmodel.common.PDRectangle.LETTER);
                    doc.addPage(page);
                    cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, page);
                    y = page.getMediaBox().getHeight() - margin;
                    cs.beginText();
                    cs.setFont(font, 14f);
                    cs.newLineAtOffset(xStart, y);
                } else {
                    cs.newLineAtOffset(0, -leading);
                    y -= leading;
                }

                // Switch back to body size (12pt) for the rest of the header
                cs.setFont(font, fontSize);

                // Project
                cs.showText(headerProject);
                if (y - leading < margin) {
                    cs.endText();
                    cs.close();
                    page = new org.apache.pdfbox.pdmodel.PDPage(org.apache.pdfbox.pdmodel.common.PDRectangle.LETTER);
                    doc.addPage(page);
                    cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, page);
                    y = page.getMediaBox().getHeight() - margin;
                    cs.beginText();
                    cs.setFont(font, fontSize);
                    cs.newLineAtOffset(xStart, y);
                } else {
                    cs.newLineAtOffset(0, -leading);
                    y -= leading;
                }

                // Date
                cs.showText(headerDate);
                if (y - leading < margin) {
                    cs.endText();
                    cs.close();
                    page = new org.apache.pdfbox.pdmodel.PDPage(org.apache.pdfbox.pdmodel.common.PDRectangle.LETTER);
                    doc.addPage(page);
                    cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, page);
                    y = page.getMediaBox().getHeight() - margin;
                    cs.beginText();
                    cs.setFont(font, fontSize);
                    cs.newLineAtOffset(xStart, y);
                } else {
                    cs.newLineAtOffset(0, -leading);
                    y -= leading;
                }

                // Transcriber
                cs.showText(headerTranscriber);
                if (y - leading < margin) {
                    cs.endText();
                    cs.close();
                    page = new org.apache.pdfbox.pdmodel.PDPage(org.apache.pdfbox.pdmodel.common.PDRectangle.LETTER);
                    doc.addPage(page);
                    cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, page);
                    y = page.getMediaBox().getHeight() - margin;
                    cs.beginText();
                    cs.setFont(font, fontSize);
                    cs.newLineAtOffset(xStart, y);
                } else {
                    cs.newLineAtOffset(0, -leading);
                    y -= leading;
                }

                // Proofreader
                cs.showText(headerProofreader);
                if (y - leading < margin) {
                    cs.endText();
                    cs.close();
                    page = new org.apache.pdfbox.pdmodel.PDPage(org.apache.pdfbox.pdmodel.common.PDRectangle.LETTER);
                    doc.addPage(page);
                    cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, page);
                    y = page.getMediaBox().getHeight() - margin;
                    cs.beginText();
                    cs.setFont(font, fontSize);
                    cs.newLineAtOffset(xStart, y);
                } else {
                    cs.newLineAtOffset(0, -leading);
                    y -= leading;
                }

                // Blank line
                if (y - leading < margin) {
                    cs.endText();
                    cs.close();
                    page = new org.apache.pdfbox.pdmodel.PDPage(org.apache.pdfbox.pdmodel.common.PDRectangle.LETTER);
                    doc.addPage(page);
                    cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, page);
                    y = page.getMediaBox().getHeight() - margin;
                    cs.beginText();
                    cs.setFont(font, fontSize);
                    cs.newLineAtOffset(xStart, y);
                } else {
                    cs.newLineAtOffset(0, -leading);
                    y -= leading;
                }

                if (notes == null) notes = "";
                String normalized = notes.replace("\r\n", "\n").replace("\r", "\n");
                String[] rawLines = normalized.split("\n", -1);

                for (String raw : rawLines) {
                    String line = raw;
                    if (line.isEmpty()) {
                        // empty line
                        if (y - leading < margin) {
                            cs.endText();
                            cs.close();
                            page = new org.apache.pdfbox.pdmodel.PDPage(org.apache.pdfbox.pdmodel.common.PDRectangle.LETTER);
                            doc.addPage(page);
                            cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, page);
                            y = page.getMediaBox().getHeight() - margin;
                            cs.beginText();
                            cs.setFont(font, fontSize);
                            cs.newLineAtOffset(xStart, y);
                        } else {
                            cs.newLineAtOffset(0, -leading);
                            y -= leading;
                        }
                        continue;
                    }

                    String[] words = line.split("\\s+");
                    StringBuilder current = new StringBuilder();

                    for (String w : words) {
                        String candidate = current.length() == 0 ? w : current + " " + w;
                        float tw = (font.getStringWidth(candidate) / 1000f) * fontSize;
                        if (tw > width) {
                            // write current
                            cs.showText(current.toString());
                            if (y - leading < margin) {
                                cs.endText();
                                cs.close();
                                page = new org.apache.pdfbox.pdmodel.PDPage(
                                    org.apache.pdfbox.pdmodel.common.PDRectangle.LETTER
                                );
                                doc.addPage(page);
                                cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, page);
                                y = page.getMediaBox().getHeight() - margin;
                                cs.beginText();
                                cs.setFont(font, fontSize);
                                cs.newLineAtOffset(xStart, y);
                            } else {
                                cs.newLineAtOffset(0, -leading);
                                y -= leading;
                            }
                            current.setLength(0);
                            current.append(w);
                        } else {
                            current.setLength(0);
                            current.append(candidate);
                        }
                    }

                    if (current.length() > 0) {
                        cs.showText(current.toString());
                        if (y - leading < margin) {
                            cs.endText();
                            cs.close();
                            page = new org.apache.pdfbox.pdmodel.PDPage(org.apache.pdfbox.pdmodel.common.PDRectangle.LETTER);
                            doc.addPage(page);
                            cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, page);
                            y = page.getMediaBox().getHeight() - margin;
                            cs.beginText();
                            cs.setFont(font, fontSize);
                            cs.newLineAtOffset(xStart, y);
                        } else {
                            cs.newLineAtOffset(0, -leading);
                            y -= leading;
                        }
                    }
                }

                cs.endText();
            } finally {
                cs.close();
            }

            doc.save(dest);
            JOptionPane.showMessageDialog(
                frame,
                "Notes exported to PDF:\n" + dest.getAbsolutePath(),
                "Export Complete",
                JOptionPane.INFORMATION_MESSAGE
            );
        } catch (Exception ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(
                frame,
                "Failed to export PDF: " + ex.getMessage(),
                "Error",
                JOptionPane.ERROR_MESSAGE
            );
        }
    }

    private void runAccessibilityTest() {
        java.util.List<String> log = new ArrayList<>();
        // Collect focusable components by walking the component tree
        java.util.List<Component> focusables = new ArrayList<>();
        collectFocusable(frame.getContentPane(), focusables);

        // Temporarily request focus for each and record
        for (Component c : focusables) {
            try {
                if (c.isShowing() && c.isFocusable()) {
                    boolean ok = c.requestFocusInWindow();
                    String name = c.getClass().getSimpleName();
                    String acc = "";
                    try {
                        acc = c.getAccessibleContext() == null ? "" : c.getAccessibleContext().getAccessibleName();
                    } catch (Exception ignored) {}
                    log.add(
                        String.format(
                            "%s - accessibleName='%s' - focusable=%s - focused=%s",
                            name,
                            acc,
                            c.isFocusable(),
                            c.isFocusOwner()
                        )
                    );
                    // small delay to allow focus events
                    try {
                        Thread.sleep(50);
                    } catch (InterruptedException ignored) {}
                }
            } catch (Exception ex) {
                log.add("ERR: " + ex.getMessage());
            }
        }

        // Show results in a scrollable dialog
        JTextArea ta = new JTextArea(String.join(System.lineSeparator(), log));
        ta.setEditable(false);
        ta.setLineWrap(true);
        ta.setWrapStyleWord(true);
        JScrollPane sp = new JScrollPane(ta);
        sp.setPreferredSize(new Dimension(600, 400));
        JOptionPane.showMessageDialog(frame, sp, "Accessibility Test Results (focus order)", JOptionPane.INFORMATION_MESSAGE);
    }

    /**
     * Recursively collects focusable components by traversing the Swing component tree.
     *
     * @param c   the current component to inspect
     * @param out an output list to which focusable components are appended in traversal order
     */
    private void collectFocusable(Component c, java.util.List<Component> out) {
        if (c == null) return;
        if (c.isFocusable()) out.add(c);
        if (c instanceof Container) {
            for (Component kid : ((Container) c).getComponents()) collectFocusable(kid, out);
        }
    }

    /**
     * Table cell renderer for the Status column. Renders non-interactive radio buttons for
     * “Acceptable” and “Unacceptable”. For section heading rows, renders a transparent empty panel.
     */
    private class RadioPanelRenderer implements javax.swing.table.TableCellRenderer {

        private final JPanel panel;
        private final JRadioButton r1, r2;

        RadioPanelRenderer() {
            panel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
            r1 = new JRadioButton("Acceptable");
            r2 = new JRadioButton("Unacceptable");
            r1.setEnabled(false);
            r2.setEnabled(false);
            panel.add(r1);
            panel.add(r2);
        }

        @Override
        public Component getTableCellRendererComponent(
            JTable table,
            Object value,
            boolean isSelected,
            boolean hasFocus,
            int row,
            int column
        ) {
            if (table.getModel() instanceof ChecklistTableModel) {
                ChecklistTableModel m = (ChecklistTableModel) table.getModel();
                if (m.isRowHeading(row)) {
                    // return an empty transparent panel for headings
                    JPanel empty = new JPanel();
                    empty.setOpaque(false);
                    return empty;
                }
            }
            int v = (value instanceof Number) ? ((Number) value).intValue() : 0;
            r1.setSelected(v == 1);
            r2.setSelected(v == 2);
            return panel;
        }
    }

    /**
     * Table cell editor for the Status column. Provides interactive radio buttons for
     * “Acceptable” and “Unacceptable” and commits the selection immediately on click.
     * Section heading rows are non-editable.
     */
    private class RadioPanelEditor extends AbstractCellEditor implements javax.swing.table.TableCellEditor {

        private final JPanel panel;
        private final JRadioButton r1, r2;

        public RadioPanelEditor() {
            panel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
            r1 = new JRadioButton("Acceptable");
            r2 = new JRadioButton("Unacceptable");
            var bg = new ButtonGroup();
            bg.add(r1);
            bg.add(r2);
            panel.add(r1);
            panel.add(r2);
            java.awt.event.ActionListener a = e -> stopCellEditing();
            r1.addActionListener(a);
            r2.addActionListener(a);
        }

        @Override
        public Object getCellEditorValue() {
            if (r1.isSelected()) return Integer.valueOf(1);
            if (r2.isSelected()) return Integer.valueOf(2);
            return Integer.valueOf(0);
        }

        @Override
        public Component getTableCellEditorComponent(JTable table, Object value, boolean isSelected, int row, int column) {
            if (table.getModel() instanceof ChecklistTableModel) {
                ChecklistTableModel m = (ChecklistTableModel) table.getModel();
                if (m.isRowHeading(row)) return null; // do not edit heading rows
            }
            int v = (value instanceof Number) ? ((Number) value).intValue() : 0;
            r1.setSelected(v == 1);
            r2.setSelected(v == 2);
            SwingUtilities.invokeLater(() -> {
                if (r1.isSelected()) r1.requestFocusInWindow();
                else if (r2.isSelected()) r2.requestFocusInWindow();
                else r1.requestFocusInWindow();
            });
            return panel;
        }
    }

    /**
     * Rebuilds the Notes field from all non-blank per-item notes in the checklist table.
     * <p>
     * Each entry is emitted in a multi-line format:
     * <pre>
     * Item X. [Item label text]
     * [Per-item note]
     *
     * </pre>
     * The Notes field is fully auto-generated from the per-item notes.
     * </p>
     */
    /**
     * Rebuilds the Notes field from all non-blank per-item notes in the checklist table.
     * <p>
     * Each entry is emitted in a multi-line format:
     * <pre>
     * Item X. [Item label text]
     * [Per-item note]
     *
     * </pre>
     * The Notes field is fully auto-generated from the per-item notes.
     * </p>
     */
    private void updateConcatenatedNotes() {
        if (taNotes == null) return;

        StringBuilder sb = new StringBuilder();
        for (ChecklistRow r : checklistRows) {
            String n = r.getPerItemNote();
            if (n != null && !n.isBlank()) {
                sb
                    .append("Item ")
                    .append(r.getIndex())
                    .append(". ")
                    .append(r.getText())
                    .append(System.lineSeparator())
                    .append(n.trim())
                    .append(System.lineSeparator())
                    .append(System.lineSeparator());
            }
        }
        taNotes.setText(sb.toString().trim());
    }

    // Announce a short message to assistive tech by moving focus to a hidden label and restoring focus.
    /**
     * Announces a short status message to assistive technologies by briefly moving focus
     * to a hidden label and then restoring focus to the previous component after a short delay.
     *
     * @param message the message to announce
     */
    private void announce(String message) {
        if (statusAnnouncer == null || frame == null) return;
        try {
            Component prev = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
            statusAnnouncer.setText(message);
            // Request focus so screen readers announce it
            SwingUtilities.invokeLater(() -> {
                statusAnnouncer.requestFocusInWindow();
            });
            // Restore focus after a short delay
            new javax.swing.Timer(400, e -> {
                try {
                    if (prev != null) prev.requestFocusInWindow();
                } catch (Exception ignored) {}
                ((javax.swing.Timer) e.getSource()).stop();
            })
                .start();
        } catch (Exception ignored) {}
    }

    /**
     * Builds the bottom panel that contains:
     * <ul>
     *   <li>A multi-line Notes text area (auto-populated from per-item notes)</li>
     *   <li>An accessibility status announcer (hidden label)</li>
     *   <li>Action buttons: Load Latest (Project), Clear Form, Export Notes to PDF, Save Responses</li>
     * </ul>
     *
     * @return the bottom JPanel with Notes and action controls
     */
    private JPanel buildBottomPanel() {
        var panel = new JPanel(new BorderLayout());
        panel.setBorder(new EmptyBorder(8, 0, 0, 0));

        taNotes = new JTextArea(6, 80);
        taNotes.setLineWrap(true);
        taNotes.setWrapStyleWord(true);
        taNotes.getAccessibleContext().setAccessibleName("Notes");
        taNotes
            .getAccessibleContext()
            .setAccessibleDescription("Overall notes for the volume; per-item notes are appended automatically");

        var notesPanel = new JPanel(new BorderLayout());
        notesPanel.add(new JLabel("Notes (explain all Unacceptable items with specific references):"), BorderLayout.NORTH);
        notesPanel.add(new JScrollPane(taNotes), BorderLayout.CENTER);

        panel.add(notesPanel, BorderLayout.CENTER);

        // Hidden announcer for accessibility: focus this briefly to make screen readers announce messages
        statusAnnouncer = new JLabel("");
        statusAnnouncer.setFocusable(true);
        statusAnnouncer.setVisible(true);
        statusAnnouncer.setPreferredSize(new Dimension(0, 0));
        statusAnnouncer.getAccessibleContext().setAccessibleName("Status Announcer");
        statusAnnouncer.getAccessibleContext().setAccessibleDescription("Hidden status announcer for accessibility events");
        panel.add(statusAnnouncer, BorderLayout.WEST);

        var btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        btnSaveResponses = new JButton("Save Responses");
        btnClearForm = new JButton("Clear Form");
        btnLoadLatest = new JButton("Load Latest (Project)");
        btnExportNotes = new JButton("Export Notes to PDF");

        btnSaveResponses.getAccessibleContext().setAccessibleName("Save Responses");
        btnSaveResponses.getAccessibleContext().setAccessibleDescription("Save the current responses to the database");
        btnClearForm.getAccessibleContext().setAccessibleName("Clear Form");
        btnLoadLatest.getAccessibleContext().setAccessibleName("Load Latest Project");
        btnExportNotes.getAccessibleContext().setAccessibleName("Export Notes to PDF");
        btnExportNotes.getAccessibleContext().setAccessibleDescription("Export the Notes field to a PDF file");

        btnSaveResponses.addActionListener(e -> onSaveResponses());
        btnClearForm.addActionListener(e -> onClear());
        btnLoadLatest.addActionListener(e -> onLoadLatestProject());
        btnExportNotes.addActionListener(e -> onExportNotesToPdf());

        btnPanel.add(btnLoadLatest);
        btnPanel.add(btnClearForm);
        btnPanel.add(btnExportNotes);
        btnPanel.add(btnSaveResponses);

        panel.add(btnPanel, BorderLayout.SOUTH);

        lblStatus = new JLabel("No project loaded.");
        panel.add(lblStatus, BorderLayout.NORTH);

        return panel;
    }

    // --- Database and initialization ---
    /**
     * Ensures the SQLite schema exists (enabling foreign keys), performs any necessary
     * lightweight migration for checklist items, pre-populates checklist items if empty,
     * and loads them into memory. Finally, it maps database item IDs into the in-memory
     * {@code checklistRows} so actions like saving responses can persist correctly.
     */
    private void ensureDatabaseAndLoadItems() {
        try (Connection conn = DriverManager.getConnection(DB_URL)) {
            try (Statement st = conn.createStatement()) {
                // Enable foreign keys
                st.execute("PRAGMA foreign_keys = ON;");

                // Create tables
                st.execute(
                    "CREATE TABLE IF NOT EXISTS projects (" +
                        "project_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                        "title TEXT NOT NULL UNIQUE," +
                        "transcriber TEXT," +
                        "proofreader TEXT," +
                        "total_volumes INTEGER CHECK(total_volumes >= 0)," +
                        "created_at DATETIME DEFAULT CURRENT_TIMESTAMP" +
                        ")"
                );

                st.execute(
                    "CREATE TABLE IF NOT EXISTS volumes (" +
                        "volume_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                        "project_id INTEGER NOT NULL," +
                        "volume_number INTEGER NOT NULL CHECK(volume_number > 0)," +
                        "notes TEXT," +
                        "created_at DATETIME DEFAULT CURRENT_TIMESTAMP," +
                        "FOREIGN KEY(project_id) REFERENCES projects(project_id) ON DELETE CASCADE," +
                        "UNIQUE(project_id, volume_number)" +
                        ")"
                );

                // checklist_items now stores section and position for ordering and display
                st.execute(
                    "CREATE TABLE IF NOT EXISTS checklist_items (" +
                        "item_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                        "description TEXT NOT NULL," +
                        "section_title TEXT NOT NULL," +
                        "pos INTEGER NOT NULL," + // position within the section
                        "UNIQUE(section_title, pos)" +
                        ")"
                );

                // Migration: detect old schema (only description column) and migrate data if needed
                // If an older table exists with only description, copy into new schema and add section/pos from SECTIONS
                try (ResultSet rs = st.executeQuery("PRAGMA table_info(checklist_items)")) {
                    boolean hasSection = false;
                    boolean hasPos = false;
                    java.util.List<String> cols = new ArrayList<>();
                    while (rs.next()) {
                        cols.add(rs.getString("name"));
                        if ("section_title".equalsIgnoreCase(rs.getString("name"))) hasSection = true;
                        if ("pos".equalsIgnoreCase(rs.getString("name"))) hasPos = true;
                    }
                    if (!(hasSection && hasPos)) {
                        // Old-ish schema detected — perform a safe migration: rename existing table, create new table, and repopulate
                        String backup = "checklist_items_old_" + System.currentTimeMillis();
                        st.execute("ALTER TABLE checklist_items RENAME TO " + backup);
                        // Recreate the new table
                        st.execute(
                            "CREATE TABLE checklist_items (" +
                                "item_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                                "description TEXT NOT NULL," +
                                "section_title TEXT NOT NULL," +
                                "pos INTEGER NOT NULL," +
                                "UNIQUE(section_title, pos)" +
                                ")"
                        );

                        // Copy data from SECTIONS into new table; if backup has descriptions, try to match them and preserve order
                        // First, load old descriptions into a list
                        java.util.List<String> oldDesc = new ArrayList<>();
                        try (ResultSet r2 = st.executeQuery("SELECT description FROM " + backup + " ORDER BY rowid ASC")) {
                            while (r2.next()) oldDesc.add(r2.getString(1));
                        } catch (SQLException ignored) {}

                        // Insert using SECTIONS ordering; if an old description matches exactly, skip duplicate
                        String ins = "INSERT INTO checklist_items(description, section_title, pos) VALUES(?,?,?)";
                        try (PreparedStatement ps = conn.prepareStatement(ins)) {
                            for (Section s : SECTIONS) {
                                for (int p = 0; p < s.items.length; p++) {
                                    String text = s.items[p];
                                    // If oldDesc contains the text, skip removal (we'll still insert but will keep order consistent)
                                    ps.setString(1, text);
                                    ps.setString(2, s.title);
                                    ps.setInt(3, p);
                                    ps.addBatch();
                                }
                            }
                            ps.executeBatch();
                        }
                    }
                }

                st.execute(
                    "CREATE TABLE IF NOT EXISTS responses (" +
                        "response_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                        "volume_id INTEGER NOT NULL," +
                        "item_id INTEGER NOT NULL," +
                        "status TEXT CHECK(status IN ('Acceptable','Unacceptable')) NOT NULL," +
                        "notes TEXT," +
                        "FOREIGN KEY(volume_id) REFERENCES volumes(volume_id) ON DELETE CASCADE," +
                        "FOREIGN KEY(item_id) REFERENCES checklist_items(item_id) ON DELETE CASCADE," +
                        "UNIQUE(volume_id, item_id)" +
                        ")"
                );
            }

            // Pre-populate checklist_items if empty
            populateChecklistItemsIfEmpty(conn);

            // Load checklist_items into memory (to get their ids)
            loadChecklistItems(conn);

            // Update the checklistRows' descriptions to use DB descriptions (in case of uniqueness or normalization)
            // Map DB checklistItems (which are only actual items) into checklistRows which include headings.
            int itemIndex = 0;
            for (int i = 0; i < checklistRows.size() && itemIndex < checklistItems.size(); i++) {
                ChecklistRow row = checklistRows.get(i);
                if (row.isHeading()) continue;
                ChecklistItem ci = checklistItems.get(itemIndex++);
                row.setItemId(ci.itemId);
                row.setText(ci.description);
                row.setIndex(itemIndex); // ensure visible numbering matches DB ordering (1-based)
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
            showError("Database initialization failed: " + ex.getMessage());
        }
    }

    /**
     * Inserts all bundled checklist items from {@code SECTIONS} into the database if the
     * {@code checklist_items} table is empty.
     *
     * @param conn an open JDBC connection
     * @throws SQLException if a database error occurs inserting checklist items
     */
    private void populateChecklistItemsIfEmpty(Connection conn) throws SQLException {
        String countSql = "SELECT COUNT(*) FROM checklist_items";
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(countSql)) {
            if (rs.next() && rs.getInt(1) > 0) return; // already populated
        }

        String insertSql = "INSERT INTO checklist_items(description, section_title, pos) VALUES(?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
            for (Section s : SECTIONS) {
                for (int p = 0; p < s.items.length; p++) {
                    ps.setString(1, s.items[p]);
                    ps.setString(2, s.title);
                    ps.setInt(3, p);
                    ps.addBatch();
                }
            }
            ps.executeBatch();
        }
    }

    /**
     * Loads all checklist items from the database ordered by section and position, and stores them
     * in {@code checklistItems}. Used to assign item IDs to the UI rows.
     *
     * @param conn an open JDBC connection
     * @throws SQLException if a database error occurs while loading
     */
    private void loadChecklistItems(Connection conn) throws SQLException {
        checklistItems.clear();
        String sql = "SELECT item_id, description, section_title, pos FROM checklist_items ORDER BY section_title ASC, pos ASC";
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                checklistItems.add(
                    new ChecklistItem(
                        rs.getInt("item_id"),
                        rs.getString("description"),
                        rs.getString("section_title"),
                        rs.getInt("pos")
                    )
                );
            }
        }
    }

    // --- Actions ---
    /** Confirm before discarding a different project's volume, including any in-progress edits. */
    private boolean confirmProjectChange(int projectId) {
        if (currentProjectId == null || currentProjectId == projectId) return true;
        return confirmClearVolume("Switch projects and clear the current volume form?", "Switch Project");
    }

    /** Prompt before clearing a populated form, even if an edit is still in progress. */
    private boolean confirmClearVolume(String question, String title) {
        boolean hasAnswers = checklistRows.stream().anyMatch(r ->
            r.hasSelection() || (r.getPerItemNote() != null && !r.getPerItemNote().isBlank())
        );
        if (!checklistTable.isEditing() && taNotes.getText().isBlank() && !hasAnswers) return true;
        return JOptionPane.showConfirmDialog(
            frame,
            question + " Unsaved changes will be lost.",
            title,
            JOptionPane.YES_NO_OPTION
        ) == JOptionPane.YES_OPTION;
    }

    /** Restore the selected number when the user decides to keep the current form. */
    private boolean confirmVolumeChange(int number) {
        String question = Objects.equals(currentVolumeNumber, number)
            ? "Reload this volume?"
            : "Switch volumes and clear the current form?";
        if (confirmClearVolume(question, "Select Volume")) return true;
        if (currentVolumeNumber != null) tfVolumeNumber.setText(currentVolumeNumber.toString());
        return false;
    }

    /** Only change the active volume after a project switch has succeeded. */
    private void selectProject(int projectId) {
        if (currentProjectId != null && currentProjectId != projectId) clearVolume();
        currentProjectId = projectId;
    }

    /**
     * Creates a new project or loads an existing one with the same title, then updates metadata fields.
     * On success, sets the current project ID and prompts the user to add/ensure a volume.
     * Shows a descriptive error dialog if an operation fails.
     */
    private void onNewProject() {
        String title = tfProjectTitle.getText().trim();
        if (title.isEmpty()) {
            showError("Project Title required.");
            return;
        }

        try (Connection conn = DriverManager.getConnection(DB_URL)) {
            conn.setAutoCommit(false);
            Integer projectId = null;
            try (PreparedStatement ps = conn.prepareStatement(INSERT_PROJECT_SQL, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, title);
                ps.setString(2, tfTranscriber.getText().trim());
                ps.setString(3, tfProofreader.getText().trim());
                ps.setObject(4, parseIntegerOrNull(tfTotalVolumes.getText().trim()));
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) projectId = keys.getInt(1);
                }
            } catch (SQLException ex) {
                // Might already exist — try to find it
                try (PreparedStatement ps2 = conn.prepareStatement(FIND_PROJECT_BY_TITLE_SQL)) {
                    ps2.setString(1, title);
                    try (ResultSet rs = ps2.executeQuery()) {
                        if (rs.next()) projectId = rs.getInt("project_id");
                    }
                }
            }
            if (projectId == null) throw new SQLException("Failed to create or find project.");
            if (!confirmProjectChange(projectId)) {
                conn.rollback();
                return;
            }

            // Update other fields in case user provided them and project pre-existed
            try (PreparedStatement up = conn.prepareStatement(UPDATE_PROJECT_SQL)) {
                up.setString(1, tfTranscriber.getText().trim());
                up.setString(2, tfProofreader.getText().trim());
                up.setObject(3, parseIntegerOrNull(tfTotalVolumes.getText().trim()));
                up.setInt(4, projectId);
                up.executeUpdate();
            }

            conn.commit();
            selectProject(projectId);
            lblStatus.setText("Project created/loaded: " + title + " (project_id=" + currentProjectId + ")");
            JOptionPane.showMessageDialog(frame, "Project ready. Now Add / Ensure Volume.");
        } catch (SQLException ex) {
            ex.printStackTrace();
            showError("Failed to create/load project: " + ex.getMessage());
        }
    }

    /**
     * Presents a selection dialog of existing projects and loads the chosen project's metadata
     * into the top fields. Updates the status label and prompts next steps.
     */
    private void onLoadProject() {
        // Present a simple selection dialog listing project titles
        try (Connection conn = DriverManager.getConnection(DB_URL)) {
            String sql = "SELECT project_id, title FROM projects ORDER BY created_at DESC";
            java.util.List<ProjectChoice> choices = new ArrayList<>();
            try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
                while (rs.next()) choices.add(new ProjectChoice(rs.getInt("project_id"), rs.getString("title")));
            }
            if (choices.isEmpty()) {
                JOptionPane.showMessageDialog(frame, "No projects found. Create one first.");
                return;
            }

            String[] titles = choices
                .stream()
                .map(c -> c.title)
                .toArray(String[]::new);
            String sel = (String) JOptionPane.showInputDialog(
                frame,
                "Select project:",
                "Load Project",
                JOptionPane.PLAIN_MESSAGE,
                null,
                titles,
                titles[0]
            );
            if (sel == null) return;
            ProjectChoice chosen = choices
                .stream()
                .filter(c -> c.title.equals(sel))
                .findFirst()
                .orElse(null);
            if (chosen == null) return;

            // Load project metadata
            try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM projects WHERE project_id = ?")) {
                ps.setInt(1, chosen.id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        if (!confirmProjectChange(chosen.id)) return;
                        selectProject(chosen.id);
                        tfProjectTitle.setText(rs.getString("title"));
                        tfTranscriber.setText(rs.getString("transcriber"));
                        tfProofreader.setText(rs.getString("proofreader"));
                        tfTotalVolumes.setText(rs.getString("total_volumes"));
                    }
                }
            }

            lblStatus.setText("Loaded project: " + sel + " (project_id=" + currentProjectId + ")");
            JOptionPane.showMessageDialog(frame, "Project loaded. Select/Add a Volume next.");
        } catch (SQLException ex) {
            ex.printStackTrace();
            showError("Failed to load projects: " + ex.getMessage());
        }
    }

    /**
     * Ensures a volume exists for the current project and the specified volume number.
     * If the volume already exists, it is loaded (including saved Notes and responses).
     * If it does not exist, it is created and made current.
     */
    private void onAddVolume() {
        if (currentProjectId == null) {
            showError("No project selected — create or load a project first.");
            return;
        }
        String vn = tfVolumeNumber.getText().trim();
        if (vn.isEmpty()) {
            showError("Volume Number required.");
            return;
        }
        int volNum;
        try {
            volNum = Integer.parseInt(vn);
            if (volNum <= 0) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            showError("Volume Number must be a positive integer.");
            return;
        }

        try (Connection conn = DriverManager.getConnection(DB_URL)) {
            // Try to find existing volume
            try (PreparedStatement ps = conn.prepareStatement(FIND_VOLUME_SQL)) {
                ps.setInt(1, currentProjectId);
                ps.setInt(2, volNum);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        if (!confirmVolumeChange(volNum)) return;
                        loadResponsesForCurrentVolume(rs.getInt("volume_id"), volNum);
                        lblStatus.setText("Loaded existing volume " + volNum + " (volume_id=" + currentVolumeId + ")");
                        JOptionPane.showMessageDialog(frame, "Existing volume loaded.");
                        return;
                    }
                }
            }

            // Keep a draft entered before the first volume, never one from a previous volume.
            boolean switching = currentVolumeId != null;
            if (switching && !confirmVolumeChange(volNum)) return;
            try (PreparedStatement ins = conn.prepareStatement(INSERT_VOLUME_SQL, Statement.RETURN_GENERATED_KEYS)) {
                ins.setInt(1, currentProjectId);
                ins.setInt(2, volNum);
                ins.setString(3, switching ? "" : taNotes.getText().trim());
                ins.executeUpdate();
                try (ResultSet k = ins.getGeneratedKeys()) {
                    if (!k.next()) throw new SQLException("Missing volume ID.");
                    int volumeId = k.getInt(1);
                    if (switching) clearVolumeResponses();
                    currentVolumeId = volumeId;
                    currentVolumeNumber = volNum;
                }
            }

            lblStatus.setText("Created volume " + volNum + " (volume_id=" + currentVolumeId + ")");
            JOptionPane.showMessageDialog(frame, "Volume created and ready. You may now Save Responses.");
        } catch (SQLException ex) {
            ex.printStackTrace();
            showError("Failed to add volume: " + ex.getMessage());
        }
    }

    /**
     * Validates that a project and volume are selected and that all checklist items
     * have a status. If there are Unacceptable items and the aggregated Notes are empty,
     * prompts for confirmation. On success, saves volume notes and all item responses.
     * Notifies assistive technologies and updates the status label.
     */
    private void onSaveResponses() {
        if (currentProjectId == null) {
            showError("No project selected.");
            return;
        }
        if (currentVolumeId == null) {
            showError("No volume selected. Use Add / Ensure Volume first.");
            return;
        }
        if (!Objects.equals(currentVolumeNumber, parseIntegerOrNull(tfVolumeNumber.getText().trim()))) {
            showError("Volume number changed. Use Add / Ensure Volume first.");
            return;
        }

        // Ensure every item has selection
        for (ChecklistRow r : checklistRows) {
            if (!r.isHeading() && !r.hasSelection()) {
                showError("Please select Acceptable or Unacceptable for item #" + r.getIndex());
                return;
            }
        }

        // If any Unacceptable and notes empty, warn
        boolean anyUnacceptable = checklistRows.stream().anyMatch(ChecklistRow::isUnacceptable);
        if (anyUnacceptable && taNotes.getText().trim().isEmpty()) {
            int resp = JOptionPane.showConfirmDialog(
                frame,
                "There are Unacceptable items but Notes are empty. Save anyway?",
                "Confirm",
                JOptionPane.YES_NO_OPTION
            );
            if (resp != JOptionPane.YES_OPTION) return;
        }

        try (Connection conn = DriverManager.getConnection(DB_URL)) {
            conn.setAutoCommit(false);

            // Update volume notes
            try (PreparedStatement upVol = conn.prepareStatement(UPDATE_VOLUME_SQL)) {
                upVol.setString(1, taNotes.getText().trim());
                upVol.setInt(2, currentVolumeId);
                upVol.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(INSERT_RESPONSE_SQL)) {
                for (ChecklistRow r : checklistRows) {
                    if (r.isHeading()) continue;
                    ps.setInt(1, currentVolumeId);
                    ps.setInt(2, r.getItemId());
                    ps.setString(3, r.isAcceptable() ? "Acceptable" : "Unacceptable");
                    // Save per-item note (may be empty)
                    String note = r.getPerItemNote();
                    ps.setString(4, note == null ? "" : note);
                    ps.addBatch();
                }
                ps.executeBatch();
            }

            conn.commit();
            JOptionPane.showMessageDialog(frame, "Responses saved.");
            lblStatus.setText("Saved: project_id=" + currentProjectId + " volume_id=" + currentVolumeId);
            // Notify assistive technologies that content changed (announce save)
            try {
                if (taNotes != null && taNotes.getAccessibleContext() != null) {
                    taNotes
                        .getAccessibleContext()
                        .firePropertyChange(javax.accessibility.AccessibleContext.ACCESSIBLE_STATE_PROPERTY, null, "saved");
                }
            } catch (Exception ignored) {}
            // Also explicitly announce via focus-switching for better screen reader reliability
            announce("Responses saved");
        } catch (SQLException ex) {
            ex.printStackTrace();
            showError("Failed to save responses: " + ex.getMessage());
        }
    }

    /**
     * Clears all form fields and checklist selections, resets per-item notes,
     * clears aggregated Notes, and resets the current project/volume context.
     * Also refreshes the table model and updates the status label.
     */
    private void onClear() {
        tfProjectTitle.setText("");
        tfTranscriber.setText("");
        tfProofreader.setText("");
        tfTotalVolumes.setText("");
        clearVolume();
        currentProjectId = null;
        lblStatus.setText("No project loaded.");
    }

    /** Reset volume-specific state without changing the project metadata. */
    private void clearVolume() {
        tfVolumeNumber.setText("");
        currentVolumeId = null;
        currentVolumeNumber = null;
        clearVolumeResponses();
    }

    /** Clear the checklist and notes without changing which volume is selected. */
    private void clearVolumeResponses() {
        if (checklistTable.isEditing()) checklistTable.getCellEditor().cancelCellEditing();
        taNotes.setText("");
        checklistRows.forEach(r -> {
            r.clearSelection();
            r.setPerItemNote("");
        });
        checklistTableModel.fireTableDataChanged();
        recalcRowHeights(checklistTable);
    }

    /**
     * Loads the most recently created project into the form fields, updates the current
     * project context, and prompts the user to add/ensure a Volume. If no projects exist,
     * shows a message dialog to inform the user.
     */
    private void onLoadLatestProject() {
        try (Connection conn = DriverManager.getConnection(DB_URL)) {
            String sql = "SELECT * FROM projects ORDER BY created_at DESC LIMIT 1";
            try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
                if (!rs.next()) {
                    JOptionPane.showMessageDialog(frame, "No projects found.");
                    return;
                }
                int projectId = rs.getInt("project_id");
                if (!confirmProjectChange(projectId)) return;
                selectProject(projectId);
                tfProjectTitle.setText(rs.getString("title"));
                tfTranscriber.setText(rs.getString("transcriber"));
                tfProofreader.setText(rs.getString("proofreader"));
                tfTotalVolumes.setText(rs.getString("total_volumes"));
                lblStatus.setText("Loaded latest project: " + rs.getString("title") + " (project_id=" + currentProjectId + ")");
                JOptionPane.showMessageDialog(frame, "Project loaded. You may Add / Ensure a Volume.");
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
            showError("Failed to load latest project: " + ex.getMessage());
        }
    }

    /**
     * Load the selected volume without changing the save target if its responses cannot be queried.
     * @param volumeId database key of the selected volume
     * @param number volume number within the project
     * @throws SQLException if the volume cannot be read
     */
    private void loadResponsesForCurrentVolume(int volumeId, int number) throws SQLException {
        try (Connection conn = DriverManager.getConnection(DB_URL)) {
            String sql = "SELECT item_id, status, notes FROM responses WHERE volume_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, volumeId);
                try (ResultSet rs = ps.executeQuery()) {
                    clearVolumeResponses();
                    currentVolumeId = volumeId;
                    currentVolumeNumber = number;
                    while (rs.next()) {
                        int itemId = rs.getInt("item_id");
                        String status = rs.getString("status");
                        String notes = rs.getString("notes");
                        for (ChecklistRow r : checklistRows) {
                            if (r.getItemId() == itemId) {
                                if ("Acceptable".equalsIgnoreCase(status)) r.setAcceptable();
                                else r.setUnacceptable();
                                r.setPerItemNote(notes == null ? "" : notes);
                                break;
                            }
                        }
                    }
                    checklistTableModel.fireTableDataChanged();
                    recalcRowHeights(checklistTable);
                    updateConcatenatedNotes();
                }
            }
            // load volume notes
            try (PreparedStatement pv = conn.prepareStatement("SELECT notes FROM volumes WHERE volume_id = ?")) {
                pv.setInt(1, currentVolumeId);
                try (ResultSet r2 = pv.executeQuery()) {
                    if (r2.next()) taNotes.setText(r2.getString("notes"));
                }
            }
        }
    }

    // --- Utilities ---
    /**
     * Shows an error dialog with the provided message. Intended for user-visible, recoverable issues.
     *
     * @param msg the error text to display in a modal dialog
     */
    private void showError(String msg) {
        JOptionPane.showMessageDialog(frame, msg, "Error", JOptionPane.ERROR_MESSAGE);
    }

    /**
     * Parses an integer from the provided string. Returns {@code null} if the input is
     * {@code null}, blank, or not a valid integer.
     *
     * @param s the source string (may be null or blank)
     * @return the parsed integer, or {@code null} if parsing fails or input is blank
     */
    private Integer parseIntegerOrNull(String s) {
        try {
            return s == null || s.isBlank() ? null : Integer.valueOf(s);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    // --- Simple inner classes ---
    private static class ChecklistItem {

        final int itemId;
        final String description;
        final String sectionTitle;
        final int pos;

        ChecklistItem(int id, String d, String sectionTitle, int pos) {
            itemId = id;
            description = d;
            this.sectionTitle = sectionTitle;
            this.pos = pos;
        }
    }

    private static class ProjectChoice {

        final int id;
        final String title;

        ProjectChoice(int id, String t) {
            this.id = id;
            this.title = t;
        }
    }

    /**
     * UI model for a single checklist row, which may be either a section heading
     * or an interactive item row with Acceptable/Unacceptable status and a per-item note.
     * <p>
     * For item rows, the panel contains:
     * <ul>
     *   <li>A wrapped, non-editable text area showing the item description (left)</li>
     *   <li>Two radio buttons for status on the right (Acceptable / Unacceptable)</li>
     * </ul>
     * The row also stores the associated database item ID and the user-entered per-item note.
     * </p>
     */
    private static class ChecklistRow {

        private int index;
        private int itemId;
        private String text;
        private boolean heading;
        private JPanel panel;
        private JRadioButton rbAcceptable, rbUnacceptable;
        private ButtonGroup group;
        private JTextArea textArea;
        private String perItemNote;

        // heading row constructor
        ChecklistRow(boolean heading, String text) {
            this.heading = heading;
            this.index = -1;
            this.text = text;
            initRowComponents();
        }

        ChecklistRow(int index, String text) {
            this.index = index;
            this.text = text;
            initRowComponents();
        }

        private void initRowComponents() {
            panel = new JPanel(new BorderLayout());
            // Left: a non-editable wrapping text area for the item description.
            textArea = new JTextArea(text);
            textArea.setFont(textArea.getFont().deriveFont(Font.PLAIN, 16f));
            textArea.setLineWrap(true);
            textArea.setWrapStyleWord(true);
            textArea.setEditable(false);
            textArea.setColumns(72);
            textArea.setOpaque(false);
            textArea.setBorder(null);
            var left = new JPanel(new BorderLayout());
            left.add(textArea, BorderLayout.CENTER);
            panel.add(left, BorderLayout.CENTER);

            // Right: fixed-width panel to place radio buttons around the 100-character column.
            var right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
            rbAcceptable = new JRadioButton("Acceptable");
            rbUnacceptable = new JRadioButton("Unacceptable");
            group = new ButtonGroup();
            group.add(rbAcceptable);
            group.add(rbUnacceptable);
            right.add(rbAcceptable);
            right.add(rbUnacceptable);

            int approxCharWidth = textArea.getFontMetrics(textArea.getFont()).charWidth('m');
            int desiredColumn = 100;
            int leftCols = 72;
            int rightWidth = Math.max(200, (desiredColumn - leftCols) * approxCharWidth);
            right.setPreferredSize(new Dimension(rightWidth, textArea.getPreferredSize().height + 6));

            panel.add(right, BorderLayout.EAST);
        }

        public JComponent getComponent() {
            return panel;
        }

        public boolean isHeading() {
            return heading;
        }

        public boolean hasSelection() {
            return rbAcceptable.isSelected() || rbUnacceptable.isSelected();
        }

        public boolean isAcceptable() {
            return rbAcceptable.isSelected();
        }

        public boolean isUnacceptable() {
            return rbUnacceptable.isSelected();
        }

        public int getIndex() {
            return index;
        }

        public void setIndex(int idx) {
            this.index = idx;
        }

        public int getItemId() {
            return itemId;
        }

        public void setItemId(int id) {
            this.itemId = id;
        }

        public String getText() {
            return text;
        }

        public void setText(String t) {
            this.text = t;
            textArea.setText(t);
        }

        public void clearSelection() {
            group.clearSelection();
        }

        public void setAcceptable() {
            rbAcceptable.setSelected(true);
        }

        public void setUnacceptable() {
            rbUnacceptable.setSelected(true);
        }

        public String getPerItemNote() {
            return perItemNote;
        }

        public void setPerItemNote(String s) {
            this.perItemNote = s == null ? "" : s;
        }
    }
}

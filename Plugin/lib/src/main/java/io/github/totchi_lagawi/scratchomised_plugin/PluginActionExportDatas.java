package io.github.totchi_lagawi.scratchomised_plugin;

import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileFilter;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.w3c.dom.NodeList;
import java.util.IdentityHashMap;
import java.util.HashMap;

import com.eteks.sweethome3d.model.Home;
import com.eteks.sweethome3d.model.ObserverCamera;
import com.eteks.sweethome3d.plugin.PluginAction;
import com.eteks.sweethome3d.viewcontroller.HomeController;

/**
 * Action pour exporter le plan SweetHome3D vers un fichier SB3 (Scratch 3.0)
 * Similaire à JSONAction de ScratchHome2.0
 */
public class PluginActionExportDatas extends PluginAction implements PropertyChangeListener {
    private LanguageManager _languageManager;
    private Home _home;
    private HomeController _homeController;
    private JFileChooser _fileChooser;
    private double _svgWidth;
    private double _svgHeight;
    
    // Variables statiques pour stocker les dimensions réelles du SVG exporté
    // Utilisées pour la conversion de coordonnées entre l'export et le temps réel
    public static double svgExportWidth = 480.0;
    public static double svgExportHeight = 360.0;

    // viewBox (si présent) : utile pour diagnostiquer l'origine réelle du repère du plan
    public static boolean svgViewBoxAvailable = false;
    public static double svgViewBoxMinX = 0.0;
    public static double svgViewBoxMinY = 0.0;
    public static double svgViewBoxWidth = 480.0;
    public static double svgViewBoxHeight = 360.0;

    // Offset (marges) détecté dans le SVG exporté (ex: groupe principal en translate(x,y)).
    // Sert à remplacer les constantes "200/60" quand boussole / règles / marges changent.
    public static boolean svgContentOffsetAvailable = false;
    public static double svgContentOffsetX = 200.0;
    public static double svgContentOffsetY = 60.0;
    
    // IDs fixes pour les assets (comme dans ScratchHome2.0)
    private static final String BACKDROP_ASSET_ID = "cd21514d0531fdffb22204e0ec5ed84a";
    private static final String OBSERVER_SPRITE_ASSET_ID = "bcf454acf82e4504149f7ffe07081dbc";

    public PluginActionExportDatas(LanguageManager languageManager, Home home, HomeController homeController) {
        this._languageManager = languageManager;
        this._home = home;
        this._homeController = homeController;
        this._fileChooser = new JFileChooser();
        putPropertyValue(Property.NAME, this._languageManager.getString("menus.export"));
        putPropertyValue(Property.MENU, this._languageManager.getString("name"));
        putPropertyValue(Property.ENABLED, true);
    }

    @Override
    public void execute() {
        // Utiliser this._home qui a été initialisé dans le constructeur
        // Si le Home est null ou vide, afficher un message d'erreur
        if (this._home == null || this._home.getFurniture().isEmpty()) {
            JOptionPane.showMessageDialog(null, this._languageManager.getString("export.no_objects"));
            return;
        }
        
        // Afficher la popup pour choisir le type d'export (comme dans ScratchHome2.0)
        boolean listOfObjects = false;
        
        // Forcer les valeurs par défaut pour éviter les chaînes vides
        String optionListOfObjects = "Un bloc avec la liste des objets";
        String optionBlockPerObject = "Un bloc par objet";
        String dialogMessage = "Choisissez le type d'export :";
        String dialogTitle = "Type d'export";
        
        // Essayer de récupérer les traductions, mais utiliser les valeurs par défaut si elles sont vides
        try {
            String temp = this._languageManager.getString("export.option_list_of_objects");
            if (temp != null && !temp.isEmpty()) {
                optionListOfObjects = temp;
            }
        } catch (Exception e) {}
        
        try {
            String temp = this._languageManager.getString("export.option_block_per_object");
            if (temp != null && !temp.isEmpty()) {
                optionBlockPerObject = temp;
            }
        } catch (Exception e) {}
        
        try {
            String temp = this._languageManager.getString("export.dialog_message");
            if (temp != null && !temp.isEmpty()) {
                dialogMessage = temp;
            }
        } catch (Exception e) {}
        
        try {
            String temp = this._languageManager.getString("export.dialog_title");
            if (temp != null && !temp.isEmpty()) {
                dialogTitle = temp;
            }
        } catch (Exception e) {}
        
        // Utiliser JOptionPane.showOptionDialog comme dans ScratchHome2.0
        Object[] options = { optionListOfObjects, optionBlockPerObject };
        
        int reply = JOptionPane.showOptionDialog(
            null, 
            dialogMessage, 
            dialogTitle, 
            JOptionPane.DEFAULT_OPTION, 
            JOptionPane.PLAIN_MESSAGE, 
            null, 
            options, 
            options[0] // Option par défaut : liste d'objets
        );
        
        // 0 = première option (liste d'objets), 1 = deuxième option (bloc par objet), -1 = fermé/annulé
        if (reply == JOptionPane.YES_OPTION || reply == 0) {
            listOfObjects = true;
        }
        if (reply == JOptionPane.CLOSED_OPTION || reply == -1) {
            return; // L'utilisateur a annulé ou fermé
        }
        
        try {
            if (listOfObjects) {
                // Export avec liste d'objets : plan 2D + observer sprite
                this.exportToSB3WithList();
            } else {
                // Export avec un bloc par objet : créer des blocs dupliqués pour chaque objet
                this.exportToSB3WithBlocksPerObject();
            }
        } catch (Exception e) {
            String errorMessage = this._languageManager.getString("export.error") + "\n" + e.getMessage();
            if (e.getCause() != null) {
                errorMessage += "\nCause: " + e.getCause().getMessage();
            }
            JOptionPane.showMessageDialog(null, 
                errorMessage, 
                this._languageManager.getString("export.error_title"), 
                JOptionPane.ERROR_MESSAGE);
            // Logger l'erreur complète avec stack trace dans le terminal
            System.err.println("[Scratchomised] Export error: " + e.getMessage());
            e.printStackTrace();
        }
    }
    

    /**
     * Exporte le plan vers un fichier SB3 avec liste d'objets (plan 2D + observer sprite)
     */
    private void exportToSB3WithList() throws Exception {
        // Configurer le file chooser
        this._fileChooser.setFileFilter(new FileFilter() {
            @Override
            public boolean accept(File f) {
                return f.isDirectory() || f.getName().toLowerCase().endsWith(".sb3");
            }

            @Override
            public String getDescription() {
                return "Scratch 3.0 Project (*.sb3)";
            }
        });

        int result = this._fileChooser.showSaveDialog(null);
        if (result != JFileChooser.APPROVE_OPTION) {
            return;
        }

        String filePath = this._fileChooser.getSelectedFile().toString();
        if (!filePath.toLowerCase().endsWith(".sb3")) {
            filePath += ".sb3";
        }

        // Créer le fichier SB3 (ZIP) avec plan 2D et observer sprite
        this.createSB3WithPlanAndObserver(filePath);
        
            JOptionPane.showMessageDialog(null, 
            this._languageManager.getString("export.success") + "\n" + filePath,
            this._languageManager.getString("export.success_title"),
            JOptionPane.INFORMATION_MESSAGE);
    }

    /**
     * Exporte le plan vers un fichier SB3 avec un bloc par objet (blocs dupliqués avec noms d'objets)
     */
    private void exportToSB3WithBlocksPerObject() throws Exception {
        // Configurer le file chooser
        this._fileChooser.setFileFilter(new FileFilter() {
            @Override
            public boolean accept(File f) {
                return f.isDirectory() || f.getName().toLowerCase().endsWith(".sb3");
            }

            @Override
            public String getDescription() {
                return "Scratch 3.0 Project (*.sb3)";
            }
        });

        int result = this._fileChooser.showSaveDialog(null);
        if (result != JFileChooser.APPROVE_OPTION) {
            return;
        }

        String filePath = this._fileChooser.getSelectedFile().toString();
        if (!filePath.toLowerCase().endsWith(".sb3")) {
            filePath += ".sb3";
        }

        // Créer le fichier SB3 (ZIP) avec plan 2D et observer sprite
        // Utiliser la même méthode mais avec typeBlocks = "blocksSimples"
        this.createSB3WithPlanAndObserver(filePath, true);
        
        JOptionPane.showMessageDialog(null, 
            this._languageManager.getString("export.success") + "\n" + filePath,
            this._languageManager.getString("export.success_title"),
            JOptionPane.INFORMATION_MESSAGE);
    }
    
    /**
     * Crée un fichier SB3 avec le plan 2D comme arrière-plan et l'observer comme sprite
     * @param blocksPerObject si true, ajoute la variable typeBlocks = "blocksSimples" pour créer des blocs individuels
     */
    private void createSB3WithPlanAndObserver(String filePath) throws Exception {
        this.createSB3WithPlanAndObserver(filePath, false);
    }

    /**
     * Crée un fichier SB3 avec le plan 2D comme arrière-plan et l'observer comme sprite
     * @param filePath chemin du fichier SB3 à créer
     * @param blocksPerObject si true, ajoute la variable typeBlocks = "blocksSimples" pour créer des blocs individuels au lieu de menus
     */
    private void createSB3WithPlanAndObserver(String filePath, boolean blocksPerObject) throws Exception {
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(filePath))) {
            // 1. Exporter le plan en SVG
            String tempDir = System.getProperty("java.io.tmpdir");
            String svgPath = tempDir + "/scratchomised_plan.svg";
            this.exportPlanToSVG(svgPath);
            
            // 2. Lire/diagnostiquer le SVG exporté (viewBox, offsets, etc.)
            // IMPORTANT: on ne rescale plus le SVG ici. Scratch rend le SVG avec un scale uniforme
            // basé sur le viewBox + des marges (letterboxing). Si on rescale aussi ici, on double-scale.
            this.resizeSVG(svgPath);
            
            // 3. Ajouter le SVG du plan au ZIP
            this.addFileToZip(zos, svgPath, BACKDROP_ASSET_ID + ".svg");
            
            // 4. Créer les listes d'objets et de lumières (comme ScratchHome2.0)
            ArrayList<String> listObjects = new ArrayList<String>();
            ArrayList<String> listLights = new ArrayList<String>();
            
            // Utiliser this._home qui a été initialisé dans le constructeur
            for (com.eteks.sweethome3d.model.HomePieceOfFurniture furniture : this._home.getFurniture()) {
                // S'assurer que chaque objet a une description unique (ID)
                if (furniture.getDescription() == null || furniture.getDescription().isEmpty()) {
                    furniture.setDescription("" + furniture.hashCode());
                }
                
                // Pour que l'extension puisse communiquer avec le serveur, on exporte un identifiant stable (id interne)
                // tout en gardant un libellé lisible. Format: "id|name(description)".
                String internalId = furniture.getId();
                String label = furniture.getName() + "(" + furniture.getDescription() + ")";
                String exportedEntry = internalId + "|" + label;
                
                // Ajouter à la liste de tous les objets
                listObjects.add(exportedEntry);
                
                // Ajouter à la liste des lumières si c'est une lumière
                // Utiliser l'interface Light (comme ScratchHome2.0) plutôt que HomeLight uniquement,
                // car certains objets peuvent implémenter Light sans être exactement une instance de HomeLight.
                if (furniture instanceof com.eteks.sweethome3d.model.Light) {
                    listLights.add(exportedEntry);
                }
            }
            
            // 5. Calculer la position de l'Observer avec la même formule que dans le temps réel
            // Utiliser les dimensions réelles du SVG exporté (svgExportWidth et svgExportHeight) 
            // pour s'assurer que les origines sont alignées entre l'export et le temps réel
            ObserverCamera observerCamera = this._home.getObserverCamera();
            float observerX = 0.0f;
            float observerY = 0.0f;
            float observerDirection = 90.0f; // Par défaut vers le haut (90° dans Scratch)
            
            if (observerCamera != null) {
                double svgWidth = PluginActionExportDatas.svgExportWidth > 0 ? PluginActionExportDatas.svgExportWidth : 480.0;
                double svgHeight = PluginActionExportDatas.svgExportHeight > 0 ? PluginActionExportDatas.svgExportHeight : 360.0;
                double offsetX = PluginActionExportDatas.svgContentOffsetAvailable ? PluginActionExportDatas.svgContentOffsetX : 200.0;
                double offsetY = PluginActionExportDatas.svgContentOffsetAvailable ? PluginActionExportDatas.svgContentOffsetY : 60.0;

                // Scratch rend le SVG en conservant le ratio: scale uniforme + padding (letterboxing).
                // On convertit donc avec le même modèle.
                double scale = Math.min(480.0 / svgWidth, 360.0 / svgHeight);
                double padX = (480.0 - svgWidth * scale) / 2.0;
                double padY = (360.0 - svgHeight * scale) / 2.0;
                
                // Conversion caméra -> coordonnées Scratch (en pixels stage)
                observerX = (float)(-240.0 + padX + (observerCamera.getX() + offsetX) * scale);
                observerY = (float)(180.0 - (padY + (observerCamera.getY() + offsetY) * scale));
                
                // ScratchHome2.0 : direction = yaw*180/PI - 90
                observerDirection = (float)((observerCamera.getYaw() * 180.0 / Math.PI) - 90.0);
            }
            
            // 6. Créer le JSON du projet avec les listes d'objets (comme ScratchHome2.0)
            String projectJson = this.createProjectJSON(observerX, observerY, observerDirection, listObjects, listLights, blocksPerObject);
            
            // 7. Ajouter le JSON au ZIP
            ZipEntry jsonEntry = new ZipEntry("project.json");
            zos.putNextEntry(jsonEntry);
            zos.write(projectJson.getBytes("UTF-8"));
            zos.closeEntry();
            
            // 8. Ajouter le SVG du sprite Observer au ZIP
            this.addObserverSpriteSVG(zos);
            
            zos.finish();
        }
    }

    /**
     * Exporte le plan en SVG (exactement comme ScratchHome2.0)
     */
    private void exportPlanToSVG(String svgPath) throws Exception {
        // Utiliser exactement la même méthode que ScratchHome2.0
        // controller.getView().exportToSVG(svgPath)
        com.eteks.sweethome3d.viewcontroller.HomeView homeView = this._homeController.getView();
        if (homeView == null) {
            throw new Exception("HomeView not available");
        }
        
        try {
            homeView.exportToSVG(svgPath);
        } catch (Exception e) {
            throw new Exception("Failed to export SVG: " + e.getMessage(), e);
        }
    }

    /**
     * Redimensionne le SVG à 480x360 (exactement comme ScratchHome2.0)
     */
    private void resizeSVG(String svgPath) throws Exception {
        // Exactement comme ScratchHome2.0 JSONAction ligne 258-293
        DocumentBuilderFactory docFactory = DocumentBuilderFactory.newInstance();
        DocumentBuilder docBuilder = docFactory.newDocumentBuilder();
        Document doc = docBuilder.parse(new File(svgPath));

        // Obtenir l'élément SVG
        Node svgNode = doc.getElementsByTagName("svg").item(0);
        NamedNodeMap attr = svgNode.getAttributes();

        // IMPORTANT (diff avec ScratchHome2.0):
        // Sur certaines versions de SweetHome3D, width/height peuvent contenir des unités/valeurs décimales
        // (ex: "1234.56px", "841.89pt"). Le replaceAll("\\D","") casse ces valeurs.
        // Le viewBox est le plus fiable car il correspond au repère interne du dessin (celui des coordonnées).
        boolean gotFromViewBox = false;
        if (svgNode instanceof Element) {
            String viewBox = ((Element) svgNode).getAttribute("viewBox");
            if (viewBox != null && !viewBox.trim().isEmpty()) {
                String[] parts = viewBox.trim().split("[,\\s]+");
                if (parts.length == 4) {
                    try {
                        double vbMinX = Double.parseDouble(parts[0]);
                        double vbMinY = Double.parseDouble(parts[1]);
                        double vbWidth = Double.parseDouble(parts[2]);
                        double vbHeight = Double.parseDouble(parts[3]);
                        if (vbWidth > 0 && vbHeight > 0) {
                            // Stocker viewBox pour diagnostic
                            PluginActionExportDatas.svgViewBoxAvailable = true;
                            PluginActionExportDatas.svgViewBoxMinX = vbMinX;
                            PluginActionExportDatas.svgViewBoxMinY = vbMinY;
                            PluginActionExportDatas.svgViewBoxWidth = vbWidth;
                            PluginActionExportDatas.svgViewBoxHeight = vbHeight;

                            this._svgWidth = vbWidth;
                            this._svgHeight = vbHeight;
                            gotFromViewBox = true;
                        }
                    } catch (NumberFormatException ignored) {
                        // fallback below
                    }
                }
            }
        }

        if (!gotFromViewBox) {
            // viewBox indisponible/illisible
            PluginActionExportDatas.svgViewBoxAvailable = false;

            // Fallback: parser width/height en conservant les décimales
            Node widthNode = attr.getNamedItem("width");
            this._svgWidth = (widthNode != null) ? parseSvgNumber(widthNode.getTextContent(), 480.0) : 480.0;

            Node heightNode = attr.getNamedItem("height");
            this._svgHeight = (heightNode != null) ? parseSvgNumber(heightNode.getTextContent(), 360.0) : 360.0;
        }
        
        // Détecter offsets/marges depuis le SVG exporté (avant modification des transforms)
        detectSvgContentOffset(doc);
        // Diagnostics structure SVG (pour comprendre marges boussole/règles)
        logSvgStructureSummary(doc, svgPath);

        // Stocker les dimensions originales du SVG exporté pour la conversion de coordonnées
        PluginActionExportDatas.svgExportWidth = this._svgWidth;
        PluginActionExportDatas.svgExportHeight = this._svgHeight;

        // Log diagnostic (fenêtre debug si dispo, sinon console)
        try {
            if (PluginActionExportDatas.svgViewBoxAvailable) {
                PluginLogger.info("SVG viewBox: minX=" + PluginActionExportDatas.svgViewBoxMinX
                        + " minY=" + PluginActionExportDatas.svgViewBoxMinY
                        + " w=" + PluginActionExportDatas.svgViewBoxWidth
                        + " h=" + PluginActionExportDatas.svgViewBoxHeight
                        + " | using w=" + this._svgWidth + " h=" + this._svgHeight
                        + " | contentOffset=" + (PluginActionExportDatas.svgContentOffsetAvailable
                            ? (PluginActionExportDatas.svgContentOffsetX + "," + PluginActionExportDatas.svgContentOffsetY)
                            : "(none)")
                        + " | build=" + PluginBuildInfo.BUILD_ID);
            } else {
                PluginLogger.info("SVG viewBox: (absent) | using w=" + this._svgWidth + " h=" + this._svgHeight
                        + " | contentOffset=" + (PluginActionExportDatas.svgContentOffsetAvailable
                            ? (PluginActionExportDatas.svgContentOffsetX + "," + PluginActionExportDatas.svgContentOffsetY)
                            : "(none)")
                        + " | build=" + PluginBuildInfo.BUILD_ID);
            }
        } catch (Exception ignored) {}
        
        // Normaliser le SVG pour Scratch:
        // - Scratch rend le backdrop dans un repère 480x360.
        // - On bake un scale uniforme + padding (letterboxing) directement dans le SVG,
        //   puis on fixe viewBox=0 0 480 360 (et width/height=480/360) pour éviter tout double-scale.

        // Calculer scale/pad (même modèle que Scratch)
        double scale = Math.min(480.0 / this._svgWidth, 360.0 / this._svgHeight);
        double padX = (480.0 - this._svgWidth * scale) / 2.0;
        double padY = (360.0 - this._svgHeight * scale) / 2.0;

        // Fixer le repère à 480x360
        if (svgNode instanceof Element) {
            Element svgEl = (Element) svgNode;
            svgEl.setAttribute("viewBox", "0 0 480 360");
            svgEl.setAttribute("width", "480");
            svgEl.setAttribute("height", "360");
        }

        // Appliquer translate+scale au groupe principal sans écraser ses transforms internes.
        // On wrappe le premier <g> dans un nouveau <g>.
        Node gNode = doc.getElementsByTagName("g").item(0);
        if (gNode != null && gNode instanceof Element) {
            Node parent = gNode.getParentNode();
            if (parent != null) {
                String ns = doc.getDocumentElement() != null ? doc.getDocumentElement().getNamespaceURI() : null;
                Element wrapper = (ns != null) ? doc.createElementNS(ns, "g") : doc.createElement("g");
                wrapper.setAttribute("transform", "translate(" + padX + "," + padY + ") scale(" + scale + ")");
                parent.replaceChild(wrapper, gNode);
                wrapper.appendChild(gNode);
            }
        }

        // Sauvegarder le SVG modifié
        TransformerFactory transformerFactory = TransformerFactory.newInstance();
        Transformer transformer = transformerFactory.newTransformer();
        DOMSource source = new DOMSource(doc);
        StreamResult result = new StreamResult(new File(svgPath));
        transformer.transform(source, result);

        // Log utile pour vérifier la normalisation
        try {
            PluginLogger.info("SVG normalized for Scratch: scale=" + scale + " pad=(" + padX + "," + padY + ")"
                    + " | build=" + PluginBuildInfo.BUILD_ID);
        } catch (Exception ignored) {}
    }

    /**
     * Extrait un nombre (double) d'une longueur SVG (ex: "1234.56px", "841.89pt", "800").
     * Ne fait pas de conversion d'unité: on veut surtout éviter de casser les décimales.
     */
    private static double parseSvgNumber(String raw, double defaultValue) {
        if (raw == null) return defaultValue;
        Matcher m = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)").matcher(raw);
        if (!m.find()) return defaultValue;
        try {
            double v = Double.parseDouble(m.group(1));
            return v > 0 ? v : defaultValue;
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    /**
     * Diagnostic: résumé structure du SVG (comptes par tag + transforms détectés).
     * On cherche où la boussole/marges se matérialisent (translate/matrix/viewport).
     */
    private static void logSvgStructureSummary(Document doc, String svgPath) {
        try {
            if (doc == null) return;
            Element root = doc.getDocumentElement();
            if (root == null) return;

            int countG = safeLength(doc.getElementsByTagName("g"));
            int countPath = safeLength(doc.getElementsByTagName("path"));
            int countText = safeLength(doc.getElementsByTagName("text"));
            int countLine = safeLength(doc.getElementsByTagName("line"));
            int countPoly = safeLength(doc.getElementsByTagName("polyline")) + safeLength(doc.getElementsByTagName("polygon"));
            int countRect = safeLength(doc.getElementsByTagName("rect"));
            int countCircle = safeLength(doc.getElementsByTagName("circle"));
            int countEllipse = safeLength(doc.getElementsByTagName("ellipse"));
            int countImage = safeLength(doc.getElementsByTagName("image"));
            int countUse = safeLength(doc.getElementsByTagName("use"));

            PluginLogger.info("SVG structure: g=" + countG + " path=" + countPath + " text=" + countText
                    + " line=" + countLine + " poly=" + countPoly + " rect=" + countRect
                    + " circle=" + countCircle + " ellipse=" + countEllipse + " image=" + countImage + " use=" + countUse
                    + " | file=" + svgPath + " | build=" + PluginBuildInfo.BUILD_ID);

            // Log transforms des premiers <g> (top 10)
            NodeList gs = doc.getElementsByTagName("g");
            int n = gs != null ? gs.getLength() : 0;
            StringBuilder sb = new StringBuilder();
            sb.append("SVG g transforms (first): ");
            int printed = 0;
            for (int i = 0; i < n && printed < 10; i++) {
                Node node = gs.item(i);
                if (!(node instanceof Element)) continue;
                Element el = (Element) node;
                String t = el.getAttribute("transform");
                String id = el.getAttribute("id");
                if (t == null || t.trim().isEmpty()) continue;
                if (printed > 0) sb.append(" | ");
                sb.append("g").append(i)
                  .append(id != null && !id.isEmpty() ? "(id=" + id + ")" : "")
                  .append(":").append(t.trim());
                printed++;
            }
            if (printed == 0) {
                sb.append("(none)");
            }
            sb.append(" | build=").append(PluginBuildInfo.BUILD_ID);
            PluginLogger.info(sb.toString());

        } catch (Exception e) {
            // ne pas casser l'export pour un log
        }
    }

    private static int safeLength(NodeList list) {
        return list != null ? list.getLength() : 0;
    }

    /**
     * Détecte un offset (marges) qui apparaît typiquement comme un transform="translate(x,y)"
     * sur le groupe principal (<g>) du plan exporté.
     *
     * Objectif: remplacer 200/60 quand l'export ajoute une boussole/règles/marges différentes.
     */
    private static void detectSvgContentOffset(Document doc) {
        // Defaults (ScratchHome2.0 historiques)
        PluginActionExportDatas.svgContentOffsetAvailable = false;
        PluginActionExportDatas.svgContentOffsetX = 200.0;
        PluginActionExportDatas.svgContentOffsetY = 60.0;

        if (doc == null) return;

        // 0) Heuristique la plus robuste: prendre la translation-only la plus fréquente sur les ancêtres des <path>.
        // Dans ton export, on voit des matrix(1,0,0,1,e,f) répétés (ex: 174.95 / 43.47) qui sont typiquement les marges.
        double[] popular = findMostCommonTranslationOnPathAncestors(doc);
        if (popular != null && (Math.abs(popular[0]) > 1e-9 || Math.abs(popular[1]) > 1e-9)) {
            PluginActionExportDatas.svgContentOffsetAvailable = true;
            PluginActionExportDatas.svgContentOffsetX = popular[0];
            PluginActionExportDatas.svgContentOffsetY = popular[1];
            PluginLogger.info("SVG contentOffset chosen from path-ancestor translation: "
                    + popular[0] + "," + popular[1] + " | build=" + PluginBuildInfo.BUILD_ID);
            return;
        }

        // Priorité: transform du premier <g> (c'est celui qu'on scale)
        Node gNode = doc.getElementsByTagName("g").item(0);
        if (gNode instanceof Element) {
            String transform = ((Element) gNode).getAttribute("transform");
            double[] t = parseOffsetFromTransform(transform);
            if (t != null && (Math.abs(t[0]) > 1e-9 || Math.abs(t[1]) > 1e-9)) {
                PluginActionExportDatas.svgContentOffsetAvailable = true;
                PluginActionExportDatas.svgContentOffsetX = t[0];
                PluginActionExportDatas.svgContentOffsetY = t[1];
                return;
            }
        }

        // Fallback: scanner tous les éléments et prendre la première translate non nulle
        Element root = doc.getDocumentElement();
        if (root == null) return;
        double[] any = findFirstOffsetInSubtree(root);
        if (any != null) {
            PluginActionExportDatas.svgContentOffsetAvailable = true;
            PluginActionExportDatas.svgContentOffsetX = any[0];
            PluginActionExportDatas.svgContentOffsetY = any[1];
        }
    }

    /**
     * Tente d'identifier le <g> "plan" en prenant l'ancêtre <g> le plus fréquent des <path>.
     * Dans les exports SH3D actuels, le plan 2D est majoritairement dessiné en <path>.
     */
    private static Element findPlanGroupFromPaths(Document doc) {
        try {
            NodeList paths = doc.getElementsByTagName("path");
            if (paths == null || paths.getLength() == 0) return null;

            IdentityHashMap<Element, Integer> counts = new IdentityHashMap<>();

            for (int i = 0; i < paths.getLength(); i++) {
                Node p = paths.item(i);
                if (!(p instanceof Element)) continue;
                Node cur = p.getParentNode();
                while (cur != null) {
                    if (cur instanceof Element) {
                        Element el = (Element) cur;
                        if ("g".equalsIgnoreCase(el.getTagName())) {
                            Integer c = counts.get(el);
                            counts.put(el, c == null ? 1 : (c + 1));
                        }
                        if ("svg".equalsIgnoreCase(el.getTagName())) {
                            break;
                        }
                    }
                    cur = cur.getParentNode();
                }
            }

            Element best = null;
            int bestCount = 0;
            for (Element el : counts.keySet()) {
                int c = counts.get(el);
                if (c > bestCount) {
                    bestCount = c;
                    best = el;
                }
            }

            if (best != null) {
                String id = best.getAttribute("id");
                String t = best.getAttribute("transform");
                PluginLogger.info("SVG planGroup detected: paths=" + paths.getLength()
                        + ", groupHits=" + bestCount
                        + (id != null && !id.isEmpty() ? ", id=" + id : "")
                        + (t != null && !t.isEmpty() ? ", transform=" + t.trim() : ", transform=(none)")
                        + " | build=" + PluginBuildInfo.BUILD_ID);
            }

            return best;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Retourne la translation (tx,ty) la plus fréquente parmi les transforms des ancêtres des <path>,
     * en ne gardant que les transforms "translation only" :
     * - translate(x,y)
     * - matrix(1,0,0,1,e,f)
     *
     * Objectif: repérer l'offset "marges" (boussole/règles) même si le planGroup lui-même n'a pas de transform.
     */
    private static double[] findMostCommonTranslationOnPathAncestors(Document doc) {
        try {
            NodeList paths = doc.getElementsByTagName("path");
            if (paths == null || paths.getLength() == 0) return null;

            // IMPORTANT: HashMap (égalité sur valeur), pas IdentityHashMap (égalité sur référence)
            HashMap<String, Integer> counts = new HashMap<>();
            // on garde aussi la valeur numérique pour la meilleure clé
            String bestKey = null;
            int bestCount = 0;

            for (int i = 0; i < paths.getLength(); i++) {
                Node p = paths.item(i);
                if (!(p instanceof Element)) continue;

                Node cur = p.getParentNode();
                while (cur != null) {
                    if (cur instanceof Element) {
                        Element el = (Element) cur;
                        if ("svg".equalsIgnoreCase(el.getTagName())) break;

                        String t = el.getAttribute("transform");
                        double[] trOnly = parseTranslationOnly(t);
                        if (trOnly != null) {
                            String key = roundKey(trOnly[0], trOnly[1]);
                            Integer c = counts.get(key);
                            int next = (c == null ? 1 : (c + 1));
                            counts.put(key, next);
                            if (next > bestCount) {
                                bestCount = next;
                                bestKey = key;
                            }
                        }
                    }
                    cur = cur.getParentNode();
                }
            }

            if (bestKey == null) return null;
            double[] best = parseKey(bestKey);
            if (best == null) return null;

            PluginLogger.info("SVG mostCommonTranslationOnPathAncestors: " + best[0] + "," + best[1]
                    + " (hits=" + bestCount + ", paths=" + paths.getLength() + ") | build=" + PluginBuildInfo.BUILD_ID);
            return best;
        } catch (Exception e) {
            return null;
        }
    }

    // On arrondit légèrement pour éviter que des flottants quasi-identiques fassent des clés différentes
    private static String roundKey(double x, double y) {
        double rx = Math.round(x * 1000.0) / 1000.0;
        double ry = Math.round(y * 1000.0) / 1000.0;
        return rx + "," + ry;
    }

    private static double[] parseKey(String key) {
        try {
            if (key == null) return null;
            String[] p = key.split(",");
            if (p.length != 2) return null;
            return new double[] { Double.parseDouble(p[0]), Double.parseDouble(p[1]) };
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Parse uniquement les transforms de translation pure :
     * - translate(x,y)
     * - matrix(1,0,0,1,e,f)
     * Ignore matrix avec scale/rotation (ex: matrix(100,...)).
     */
    private static double[] parseTranslationOnly(String transform) {
        if (transform == null) return null;
        String s = transform.trim();
        if (s.isEmpty()) return null;

        // translate(...)
        double[] t = parseTranslate(transform);
        if (t != null) return t;

        // matrix(...)
        int idx = s.indexOf("matrix(");
        if (idx >= 0) {
            int start = idx + "matrix(".length();
            int end = s.indexOf(")", start);
            if (end > start) {
                String inside = s.substring(start, end).trim();
                String[] parts = inside.split("[,\\s]+");
                if (parts.length == 6) {
                    try {
                        double a = Double.parseDouble(parts[0]);
                        double b = Double.parseDouble(parts[1]);
                        double c = Double.parseDouble(parts[2]);
                        double d = Double.parseDouble(parts[3]);
                        double e = Double.parseDouble(parts[4]);
                        double f = Double.parseDouble(parts[5]);

                        // translation-only si matrice identité + translation
                        if (Math.abs(a - 1.0) < 1e-9 && Math.abs(d - 1.0) < 1e-9
                                && Math.abs(b) < 1e-9 && Math.abs(c) < 1e-9) {
                            return new double[] { e, f };
                        }
                    } catch (NumberFormatException ignored) {}
                }
            }
        }
        return null;
    }

    private static double[] findFirstOffsetInSubtree(Element node) {
        if (node == null) return null;
        String transform = node.getAttribute("transform");
        double[] t = parseOffsetFromTransform(transform);
        if (t != null && (Math.abs(t[0]) > 1e-9 || Math.abs(t[1]) > 1e-9)) {
            return t;
        }

        Node child = node.getFirstChild();
        while (child != null) {
            if (child instanceof Element) {
                double[] found = findFirstOffsetInSubtree((Element) child);
                if (found != null) return found;
            }
            child = child.getNextSibling();
        }
        return null;
    }

    /**
     * Extrait un offset (tx,ty) depuis un attribut transform SVG.
     * Supporte:
     * - translate(x y) / translate(x,y)
     * - matrix(a b c d e f) / matrix(a,b,c,d,e,f)  -> offset = (e,f)
     *
     * Si plusieurs transforms sont présents, on prend la première occurrence compatible.
     */
    private static double[] parseOffsetFromTransform(String transform) {
        if (transform == null) return null;
        String s = transform.trim();
        if (s.isEmpty()) return null;

        // 1) translate(...)
        double[] t = parseTranslate(transform);
        if (t != null) return t;

        // 2) matrix(... e f)
        int idx = s.indexOf("matrix(");
        if (idx >= 0) {
            int start = idx + "matrix(".length();
            int end = s.indexOf(")", start);
            if (end > start) {
                String inside = s.substring(start, end).trim();
                String[] parts = inside.split("[,\\s]+");
                if (parts.length == 6) {
                    try {
                        double e = Double.parseDouble(parts[4]);
                        double f = Double.parseDouble(parts[5]);
                        return new double[] { e, f };
                    } catch (NumberFormatException ignored) {}
                }
            }
        }

        return null;
    }

    private static double[] parseTranslate(String transform) {
        if (transform == null) return null;
        String s = transform.trim();
        if (s.isEmpty()) return null;
        int idx = s.indexOf("translate(");
        if (idx < 0) return null;
        int start = idx + "translate(".length();
        int end = s.indexOf(")", start);
        if (end < 0) return null;
        String inside = s.substring(start, end).trim();
        if (inside.isEmpty()) return null;
        String[] parts = inside.split("[,\\s]+");
        if (parts.length < 1) return null;
        try {
            double x = Double.parseDouble(parts[0]);
            double y = (parts.length >= 2) ? Double.parseDouble(parts[1]) : 0.0;
            return new double[] { x, y };
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Ajoute un fichier au ZIP
     */
    private void addFileToZip(ZipOutputStream zos, String filePath, String zipEntryName) throws IOException {
        ZipEntry entry = new ZipEntry(zipEntryName);
        zos.putNextEntry(entry);
        
        try (FileInputStream fis = new FileInputStream(filePath)) {
            byte[] buffer = new byte[1024];
            int bytesRead;
            while ((bytesRead = fis.read(buffer)) != -1) {
                zos.write(buffer, 0, bytesRead);
            }
        }
        
        zos.closeEntry();
    }

    /**
     * Crée le JSON du projet Scratch avec les listes d'objets (comme ScratchHome2.0)
     * @param blocksPerObject si true, ajoute la variable typeBlocks = "blocksSimples" pour créer des blocs individuels
     */
    private String createProjectJSON(float observerX, float observerY, float observerDirection, 
                                     ArrayList<String> listObjects, ArrayList<String> listLights, boolean blocksPerObject) {
        // Créer le JSON du projet (similaire à ScratchHome2.0 ligne 334-342)
        StringBuilder json = new StringBuilder();
        json.append("{");
        json.append("\"targets\":[");
        
        // Stage avec le backdrop SVG
        json.append("{");
        json.append("\"isStage\":true,");
        json.append("\"name\":\"Stage\",");
        // Variables Scratch standard pour configurer l'extension (apparaissent dans la catégorie Variables)
        // IDs stables pour que l'extension puisse les retrouver.
        json.append("\"variables\":{");
        json.append("\"ScratchomisedServerAddressVar\":[\"Scratchomised - adresse du serveur\",\"127.0.0.1\"],");
        json.append("\"ScratchomisedServerPortVar\":[\"Scratchomised - port du serveur\",80]");
        json.append("},");
        json.append("\"lists\":{},");
        json.append("\"broadcasts\":{},");
        json.append("\"blocks\":{},");
        json.append("\"comments\":{},");
        json.append("\"currentCostume\":0,");
        json.append("\"costumes\":[{");
        json.append("\"assetId\":\"").append(BACKDROP_ASSET_ID).append("\",");
        json.append("\"name\":\"arrière plan1\",");
        json.append("\"md5ext\":\"").append(BACKDROP_ASSET_ID).append(".svg\",");
        json.append("\"dataFormat\":\"svg\",");
        json.append("\"rotationCenterX\":240,");
        json.append("\"rotationCenterY\":180");
        json.append("}],");
        json.append("\"sounds\":[],");
        json.append("\"volume\":100,");
        json.append("\"layerOrder\":0,");
        json.append("\"tempo\":60,");
        json.append("\"videoTransparency\":50,");
        json.append("\"videoState\":\"on\",");
        json.append("\"textToSpeechLanguage\":null");
        json.append("},");
        
        // Sprite Observer avec listes (noms traduits)
        json.append("{");
        json.append("\"isStage\":false,");
        json.append("\"name\":\"Observer\",");
        
        // Variables dans le sprite Observer
        json.append("\"variables\":{");
        if (blocksPerObject) {
            // Ajouter la variable typeBlocks = "blocksSimples" pour indiquer à l'extension de créer des blocs individuels
            // ID de la variable typeBlocks (comme dans ScratchHome2.0)
            json.append("\"L^i{fNhE#uQ8.g=D;O~O\":[\"typeBlocks\",\"blocksSimples\"]");
        }
        json.append("},");
        
        // Listes dans le sprite Observer avec noms traduits
        json.append("\"lists\":{");
        // Liste de tous les objets - nom traduit
        String objectListName = "object list";
        try {
            String translatedName = this._languageManager.getString("export.list_object_list_name");
            if (translatedName != null && !translatedName.isEmpty()) {
                objectListName = translatedName;
            }
        } catch (Exception e) {
            // Utiliser la valeur par défaut si la traduction échoue
        }
        json.append("\"CNn7j*SP0QT%rN4=j[xz\":[\"").append(objectListName).append("\",[");
        if (!listObjects.isEmpty()) {
            json.append("\"").append(listObjects.get(0)).append("\"");
            for (int i = 1; i < listObjects.size(); i++) {
                json.append(",\"").append(listObjects.get(i)).append("\"");
            }
        }
        json.append("]],");
        // Liste des lumières - nom traduit
        String lampListName = "lamp list";
        try {
            String translatedName = this._languageManager.getString("export.list_lamp_list_name");
            if (translatedName != null && !translatedName.isEmpty()) {
                lampListName = translatedName;
            }
        } catch (Exception e) {
            // Utiliser la valeur par défaut si la traduction échoue
        }
        json.append("\"GoN|030ruZ,{H+4$)C-$\":[\"").append(lampListName).append("\",[");
        if (!listLights.isEmpty()) {
            json.append("\"").append(listLights.get(0)).append("\"");
            for (int i = 1; i < listLights.size(); i++) {
                json.append(",\"").append(listLights.get(i)).append("\"");
            }
        }
        json.append("]]");
        json.append("},");
        
        json.append("\"broadcasts\":{},");
        json.append("\"blocks\":{},");
        json.append("\"comments\":{},");
        json.append("\"currentCostume\":0,");
        json.append("\"costumes\":[{");
        json.append("\"assetId\":\"").append(OBSERVER_SPRITE_ASSET_ID).append("\",");
        json.append("\"name\":\"costume1\",");
        json.append("\"bitmapResolution\":1,");
        json.append("\"md5ext\":\"").append(OBSERVER_SPRITE_ASSET_ID).append(".svg\",");
        json.append("\"dataFormat\":\"svg\",");
        json.append("\"rotationCenterX\":8,");
        json.append("\"rotationCenterY\":8");
        json.append("}],");
        json.append("\"sounds\":[],");
        json.append("\"volume\":100,");
        json.append("\"layerOrder\":1,");
        json.append("\"visible\":true,");
        json.append("\"x\":").append(observerX).append(",");
        json.append("\"y\":").append(observerY).append(",");
        json.append("\"size\":200,");
        json.append("\"direction\":").append(observerDirection).append(",");
        json.append("\"draggable\":false,");
        json.append("\"rotationStyle\":\"all around\"");
        json.append("}");
        
        json.append("],");
        json.append("\"monitors\":[],");
        // Référencer l'extension scratchomised
        json.append("\"extensions\":[\"scratchomised\"],");
        json.append("\"meta\":{");
        // Le semver doit commencer par "3." pour correspondre au pattern attendu par Scratch
        // Pattern attendu : ^(3\.[0-9]+\.[0-9]+)$
        json.append("\"semver\":\"3.0.0\",");
        json.append("\"vm\":\"0.2.0\",");
        json.append("\"agent\":\"Scratchomised/0.1.0\"");
        json.append("}");
        json.append("}");
        
        return json.toString();
    }

    /**
     * Ajoute le SVG du sprite Observer au ZIP
     */
    private void addObserverSpriteSVG(ZipOutputStream zos) throws IOException {
        ZipEntry entry = new ZipEntry(OBSERVER_SPRITE_ASSET_ID + ".svg");
        zos.putNextEntry(entry);
        
        // Charger le SVG depuis les ressources
        InputStream is = this.getClass().getResourceAsStream("/io/github/totchi_lagawi/scratchomised_plugin/observer_sprite.svg");
        if (is == null) {
            throw new FileNotFoundException("Observer sprite SVG not found in resources");
        }
        
        byte[] buffer = new byte[1024];
        int bytesRead;
        while ((bytesRead = is.read(buffer)) != -1) {
            zos.write(buffer, 0, bytesRead);
        }
        is.close();
        
        zos.closeEntry();
    }

    @Override
    public void propertyChange(PropertyChangeEvent event) {
        if ("LANGUAGE".equals(event.getPropertyName())) {
            putPropertyValue(Property.MENU, this._languageManager.getString("name"));
            putPropertyValue(Property.NAME, this._languageManager.getString("menus.export"));
        }
    }
}

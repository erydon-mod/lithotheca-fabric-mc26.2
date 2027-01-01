package com.oliver.lithotheca.client.screen;

import com.oliver.lithotheca.catalogue.CatalogueProfiles;
import com.oliver.lithotheca.catalogue.CatalogueProfiles.Source;
import com.oliver.lithotheca.client.LithothecaProfileClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;
import javax.swing.JFileChooser;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

final class LithothecaProfilesScreen extends Screen {
    private static final String WEBSITE = "https://www.erydon.co.uk/collection/lithotheca/profiles";
    private static final int PANEL_HEIGHT = 185;
    private static final int SOURCE_ROW_HEIGHT = 16;

    private final LithothecaScreen parent;
    private String requestedSource;
    private List<Source> sources = List.of();
    private Source source;
    private LithothecaTheme theme;
    private LithothecaTheme.Button sourceSelect;
    private int sourceFirst;
    private int sourceHighlight;
    private Button writeAndReadTypedOrThrow;
    private Button remove;
    private Button export;
    private Button useCode;
    private Button importFile;
    private EditBox code;
    private Component notice = Component.empty();
    private String availableProfile;
    private int lookupRevision;
    private boolean started;
    private boolean busy;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;

    LithothecaProfilesScreen(LithothecaScreen parent, String requestedSource) {
        super(tr("title"));
        this.parent = parent;
        this.requestedSource = requestedSource;
    }

    @Override
    protected void init() {
        theme = new LithothecaTheme(minecraft);
        panelWidth = Math.min(width - 20, 364);
        panelLeft = (width - panelWidth) / 2;
        panelTop = Math.max(2, (height - PANEL_HEIGHT) / 2);
        int left = panelLeft + 14;
        int innerWidth = panelWidth - 28;
        int half = (innerWidth - 6) / 2;
        int right = left + half + 6;

        sources = CatalogueProfiles.sources();
        source = sources.stream().filter(candidate -> candidate.modId().equals(requestedSource))
                .findFirst().orElse(sources.isEmpty() ? null : sources.get(0));
        sourceSelect = null;
        if (source != null) {
            sourceSelect = addRenderableWidget(theme.new Button(font, left, panelTop + 39, innerWidth, 18,
                    sourceLabel(), button -> toggleSources()));
            sourceSelect.dropdown = true;
            sourceSelect.setHelp(tr("hint.source"));
        }
        writeAndReadTypedOrThrow = action(left, 62, half, "apply", this::applyAvailable);
        remove = action(right, 62, innerWidth - half - 6, "remove", this::removeProfile);
        action(left, 85, half, "create", this::openWebsite);
        export = action(right, 85, innerWidth - half - 6, "export", this::exportManifest);

        String previousCode = code == null ? "" : code.getValue();
        code = addRenderableWidget(new EditBox(font, left, panelTop + 109, half, 18, tr("code")));
        code.setMaxLength(48);
        code.setHint(tr("code"));
        code.setTooltip(Tooltip.create(tr("hint.code")));
        code.setTooltipDelay(java.time.Duration.ofMillis(500));
        code.setValue(previousCode);
        useCode = action(right, 109, innerWidth - half - 6, "use_code", this::applyCode);
        code.setResponder(value -> updateControls());
        importFile = action(left, 133, half, "import_file", this::chooseProfile);
        addRenderableWidget(theme.new Button(font, right, panelTop + 133, innerWidth - half - 6,
                18, Component.translatable("gui.done"), button -> onClose())).setHelp(tr("hint.done"));
        if (!started) {
            started = true;
            lookUp();
        }
        updateControls();
    }

    private Button action(int x, int y, int width, String label, Runnable action) {
        Component translated = tr(label);
        LithothecaTheme.Button button = addRenderableWidget(theme.new Button(font, x, panelTop + y,
                width, 18, translated, ignored -> action.run()));
        button.setHelp(tr("hint." + label));
        return button;
    }

    private Component sourceLabel() {
        return Component.translatable("screen.lithotheca.facet_value", tr("source"), Component.literal(source.displayName()));
    }

    private boolean sourcesOpen() {
        return sourceSelect != null && sourceSelect.selected;
    }

    private void toggleSources() {
        sourceSelect.selected = !sourcesOpen();
        if (!sourcesOpen()) return;
        sourceFirst = 0;
        highlightSource(sources.indexOf(source));
    }

    private void closeSources() {
        if (sourceSelect != null) sourceSelect.selected = false;
    }

    private int sourceMenuY() {
        return sourceSelect.getY() + sourceSelect.getHeight() + 2;
    }

    private int sourceRows() {
        int bottom = Math.min(height - 3, panelTop + PANEL_HEIGHT - 5);
        return Math.min(sources.size(), Math.max(1, (bottom - sourceMenuY()) / SOURCE_ROW_HEIGHT));
    }

    private void scrollSources(int first) {
        int rows = sourceRows();
        sourceFirst = Math.clamp(first, 0, sources.size() - rows);
        sourceHighlight = Math.clamp(sourceHighlight, sourceFirst, sourceFirst + rows - 1);
    }

    private void highlightSource(int index) {
        sourceHighlight = Math.clamp(index, 0, sources.size() - 1);
        if (sourceHighlight < sourceFirst) sourceFirst = sourceHighlight;
        int rows = sourceRows();
        if (sourceHighlight >= sourceFirst + rows) sourceFirst = sourceHighlight - rows + 1;
    }

    private boolean insideSourceMenu(double x, double y) {
        return x >= sourceSelect.getX() && x < sourceSelect.getX() + sourceSelect.getWidth()
                && y >= sourceMenuY() && y < sourceMenuY() + sourceRows() * SOURCE_ROW_HEIGHT;
    }

    private void selectSource(int index) {
        closeSources();
        Source choice = sources.get(index);
        if (choice.equals(source)) return;
        source = choice;
        requestedSource = choice.modId();
        Component label = sourceLabel();
        sourceSelect.setMessage(label);
        sourceSelect.setHelp(tr("hint.source"));
        lookUp();
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        int button = event.button();
        if (!sourcesOpen()) return super.mouseClicked(event, doubleClick);
        if (button == InputConstants.MOUSE_BUTTON_LEFT && insideSourceMenu(x, y)) {
            int rows = sourceRows();
            int right = sourceSelect.getX() + sourceSelect.getWidth();
            if (sources.size() > rows && x >= right - LithothecaTheme.DROPDOWN_SCROLLBAR_WIDTH) {
                scrollSources(LithothecaTheme.dropdownScrollTo(y, sourceMenuY() + 1,
                        rows * SOURCE_ROW_HEIGHT - 2, rows, sources.size()));
            } else {
                selectSource(sourceFirst + (int) (y - sourceMenuY()) / SOURCE_ROW_HEIGHT);
            }
        } else {
            closeSources();
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double amount) {
        if (!sourcesOpen()) return super.mouseScrolled(x, y, horizontal, amount);
        if (amount != 0) scrollSources(sourceFirst + (amount > 0 ? -1 : 1));
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent input) {
        int keyCode = input.key(), scanCode = input.scancode(), modifiers = input.modifiers();
        if (!sourcesOpen()) return super.keyPressed(input);
        switch (keyCode) {
            case InputConstants.KEY_UP -> highlightSource(sourceHighlight - 1);
            case InputConstants.KEY_DOWN -> highlightSource(sourceHighlight + 1);
            case InputConstants.KEY_HOME -> highlightSource(0);
            case InputConstants.KEY_END -> highlightSource(sources.size() - 1);
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER, InputConstants.KEY_SPACE -> selectSource(sourceHighlight);
            case InputConstants.KEY_ESCAPE -> closeSources();
            case InputConstants.KEY_TAB -> {
                closeSources();
                return super.keyPressed(input);
            }
            default -> { return false; }
        }
        return true;
    }

    private void lookUp() {
        int revision = ++lookupRevision;
        availableProfile = null;
        if (source == null) {
            notice = tr("no_sources");
        } else if (CatalogueProfiles.status(source.modId()).active()) {
            notice = tr("installed");
        } else {
            notice = tr("checking");
            var game = minecraft;
            LithothecaProfileClient.findByMod(source.modId(), source.modVersion()).whenComplete((result, error) ->
                    game.execute(() -> {
                        if (revision != lookupRevision) return;
                        if (error != null) {
                            notice = tr("unavailable");
                        } else {
                            availableProfile = result.orElse(null);
                            notice = tr(availableProfile == null ? "no_match" : "available");
                        }
                        updateControls();
                    }));
        }
        updateControls();
    }

    private void applyAvailable() {
        String profile = availableProfile;
        Source selected = source;
        if (profile == null || selected == null) return;
        applyProfile(() -> install(profile));
    }

    private void applyCode() {
        String installCode = code.getValue().strip().toLowerCase(Locale.ROOT);
        if (!installCode.matches("[a-f0-9]{32}")) return;
        begin("installing");
        code.setValue("");
        var game = minecraft;
        LithothecaProfileClient.findByCode(installCode)
                .thenApplyAsync(result -> result.map(this::install))
                .whenComplete((result, error) -> game.execute(() -> {
                    if (error != null) {
                        finish(tr("install_failed"));
                    } else {
                        if (result.isPresent()) finishInstall(result.get());
                        else finish(tr("code_missing"));
                    }
                }));
    }

    private CatalogueProfiles.Status install(String json) {
        try {
            return CatalogueProfiles.importProfile(json);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private void applyProfile(Supplier<CatalogueProfiles.Status> installer) {
        if (busy) return;
        begin("installing");
        var game = minecraft;
        CompletableFuture.supplyAsync(installer).whenComplete((result, error) -> game.execute(() -> {
            if (error == null) finishInstall(result);
            else finish(tr("install_failed"));
        }));
    }

    private void finishInstall(CatalogueProfiles.Status installed) {
        finish(tr("installed"));
        if (minecraft.gui.screen() == this) {
            onClose();
            parent.browseProfile(installed.modId());
        }
    }

    private void chooseProfile() {
        chooseFile(false);
    }

    private void chooseFile(boolean export) {
        var selected = source;
        javax.swing.SwingUtilities.invokeLater(() -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("JSON", "json"));
            if (export) chooser.setSelectedFile(new java.io.File(selected.modId() + "-block-list.json"));
            int result = export ? chooser.showSaveDialog(null) : chooser.showOpenDialog(null);
            if (result != JFileChooser.APPROVE_OPTION) return;
            Path file = chooser.getSelectedFile().toPath();
            if (export && java.nio.file.Files.exists(file) && javax.swing.JOptionPane.showConfirmDialog(null,
                    file.toString(), tr("export").getString(), javax.swing.JOptionPane.YES_NO_OPTION) != 0) return;
            minecraft.execute(() -> {
                if (minecraft.gui.screen() != this) return;
                if (export) exportManifest(selected.modId(), file);
                else importProfileFile(file);
            });
        });
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        if (files.size() == 1 && files.get(0).getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".lithotheca.json")) {
            importProfileFile(files.get(0));
        } else {
            notice = tr("drop_file");
        }
    }

    private void importProfileFile(Path path) {
        applyProfile(() -> {
            try {
                return CatalogueProfiles.importProfile(path);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private void removeProfile() {
        if (source == null) return;
        try {
            if (CatalogueProfiles.removeProfile(source.modId())) {
                notice = tr("removed");
            }
        } catch (IOException e) {
            notice = tr("remove_failed");
        }
        updateControls();
    }

    private void exportManifest() {
        if (source == null) return;
        chooseFile(true);
    }

    private void exportManifest(String modId, Path file) {
        begin("exporting");
        var game = minecraft;
        CompletableFuture.runAsync(() -> {
            try {
                CatalogueProfiles.exportManifest(modId, file);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }).whenComplete((result, error) -> game.execute(() -> finish(tr(error == null ? "exported" : "export_failed"))));
    }

    private void openWebsite() {
        String suffix = source == null ? "" : "?modId=" + URLEncoder.encode(source.modId(), StandardCharsets.UTF_8)
                + "&modVersion=" + URLEncoder.encode(source.modVersion(), StandardCharsets.UTF_8);
        net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, URI.create(WEBSITE + suffix), false);
    }

    private void begin(String label) {
        ++lookupRevision;
        closeSources();
        busy = true;
        notice = tr(label);
        updateControls();
    }

    private void finish(Component message) {
        busy = false;
        notice = message;
        updateControls();
    }

    private void updateControls() {
        if (sourceSelect != null) sourceSelect.active = !busy;
        writeAndReadTypedOrThrow.active = !busy && availableProfile != null;
        remove.active = !busy && source != null && CatalogueProfiles.status(source.modId()).installed();
        export.active = !busy && source != null;
        useCode.active = !busy && code.getValue().strip().toLowerCase(Locale.ROOT).matches("[a-f0-9]{32}");
        importFile.active = !busy;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor flush, int mouseX, int mouseY, float partialTick) {
        theme.backdrop(flush, width, height);
        theme.panel(flush, panelLeft, panelTop, panelWidth, PANEL_HEIGHT);
        theme.heading(flush, font, title, panelLeft + 14, panelTop + 8, panelWidth - 28, 26);
        flush.textWithWordWrap(font, notice, panelLeft + 14,
                panelTop + (source == null ? 43 : 158), panelWidth - 28, LithothecaTheme.INK);
        boolean overMenu = sourcesOpen() && insideSourceMenu(mouseX, mouseY);
        if (overMenu) super.extractRenderState(flush, -1, -1, partialTick);
        else super.extractRenderState(flush, mouseX, mouseY, partialTick);
        if (sourcesOpen()) renderSources(flush, mouseX, mouseY);
    }

    private void renderSources(GuiGraphicsExtractor flush, int mouseX, int mouseY) {
        int x = sourceSelect.getX();
        int width = sourceSelect.getWidth();
        int top = sourceMenuY();
        int rows = sourceRows();
        int height = rows * SOURCE_ROW_HEIGHT;
        int contentWidth = width - (sources.size() > rows ? LithothecaTheme.DROPDOWN_SCROLLBAR_WIDTH : 0);
        flush.pose().pushMatrix();
        theme.dropdownPanel(flush, x, top, width, height);
        Source hoveredSource = null;
        for (int row = 0; row < rows; row++) {
            int index = sourceFirst + row;
            int y = top + row * SOURCE_ROW_HEIGHT;
            boolean hovered = mouseX >= x && mouseX < x + contentWidth && mouseY >= y && mouseY < y + SOURCE_ROW_HEIGHT;
            if (hovered) hoveredSource = sources.get(index);
            if (hovered || index == sourceHighlight) {
                flush.fill(x + 1, y + 1, x + contentWidth - 1, y + SOURCE_ROW_HEIGHT - 1, LithothecaTheme.SELECTED);
            }
            Component label = LithothecaTheme.fit(font, Component.literal(sources.get(index).displayName()), contentWidth - 12);
            flush.text(font, label, x + 6, y + 4, LithothecaTheme.INK, false);
        }
        theme.dropdownScrollbar(flush, x + width, top + 1, height - 2, sourceFirst, rows, sources.size());
        if (hoveredSource != null) {
            flush.setTooltipForNextFrame(List.of(Component.literal(hoveredSource.displayName()).getVisualOrderText(),
                    Component.literal(hoveredSource.modId() + " · " + hoveredSource.modVersion()).getVisualOrderText()), mouseX, mouseY);
        }
        flush.pose().popMatrix();
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static Component tr(String key) {
        return Component.translatable("screen.lithotheca.profiles." + key);
    }
}

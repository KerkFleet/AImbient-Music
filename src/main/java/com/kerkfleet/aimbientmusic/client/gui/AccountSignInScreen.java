package com.kerkfleet.aimbientmusic.client.gui;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.MusicSystemManager;
import com.kerkfleet.aimbientmusic.configuration.ConnectionConfig;
import com.kerkfleet.aimbientmusic.configuration.ConnectionMode;
import com.kerkfleet.aimbientmusic.configuration.HostAllowlist;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedAccountSnapshot;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Client-only hosted account sign-in screen. Opening makes no network request.
 * Title Screen has no world, so init, tick, and render never read a player or
 * level. Done, Back, Cancel, and Esc return to the parent screen.
 */
@OnlyIn(Dist.CLIENT)
public class AccountSignInScreen extends Screen {

    private final Screen parent;
    private final AccountSignInSession session;
    private final RemoteHttpTransport transport;
    private AccountSignInView shownView;
    private String shownStatus = "";

    /**
     * @param parent screen restored on Back, Done, Cancel, or Esc
     */
    public AccountSignInScreen(Screen parent) {
        this(parent, createDefaultSession());
    }

    AccountSignInScreen(Screen parent, SessionBundle bundle) {
        super(Component.translatable(AccountSignInCopy.TITLE));
        this.parent = parent;
        this.transport = bundle.transport();
        this.session = bundle.session();
    }

    /**
     * Parent screen restored when this screen closes.
     *
     * @return parent screen, or {@code null}
     */
    Screen parentScreen() {
        return parent;
    }

    @Override
    protected void init() {
        if (!session.isOpen()) {
            session.open();
        }
        rebuildSignInWidgets();
    }

    @Override
    public void tick() {
        session.tick();
        AccountSignInSnapshot snapshot = session.snapshot();
        if (snapshot.view() != shownView || !snapshot.statusText().equals(shownStatus)) {
            rebuildSignInWidgets();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        AccountSignInSnapshot snapshot = session.snapshot();
        if (snapshot.view() != AccountSignInView.AUTHORIZING) {
            graphics.drawCenteredString(this.font, this.title, this.width / 2,
                    AccountSignInLayout.TITLE_Y, 0xFFFFFF);
        }
        drawView(graphics, snapshot);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        leaveToParent();
    }

    @Override
    public void removed() {
        session.cancel();
        session.close();
        if (session.signOutInFlight()) {
            session.whenSignOutFinished(transport::close);
        } else {
            transport.close();
        }
        super.removed();
    }

    @Override
    protected void rebuildWidgets() {
        rebuildSignInWidgets();
    }

    private void rebuildSignInWidgets() {
        clearWidgets();
        AccountSignInSnapshot snapshot = session.snapshot();
        shownView = snapshot.view();
        shownStatus = snapshot.statusText();
        int buttonX = AccountSignInLayout.buttonX(this.width);
        int buttonWidth = AccountSignInLayout.BUTTON_WIDTH;
        int buttonHeight = AccountSignInLayout.BUTTON_HEIGHT;
        switch (snapshot.view()) {
            case SIGNED_OUT -> {
                List<AccountSignInLayout.PlacedLine> lines = signedOutLines();
                addButton(buttonX, AccountSignInLayout.signedOutStartY(lines), buttonWidth, buttonHeight,
                        AccountSignInCopy.START, button -> session.startSignIn());
                addButton(buttonX, AccountSignInLayout.signedOutBackY(lines), buttonWidth, buttonHeight,
                        AccountSignInCopy.BACK, button -> leaveToParent());
            }
            case STARTING -> addButton(buttonX, AccountSignInLayout.STARTING_CANCEL_Y, buttonWidth,
                    buttonHeight, AccountSignInCopy.CANCEL, button -> leaveToParent());
            case AUTHORIZING -> {
                Button openBrowser = addButton(buttonX, AccountSignInLayout.AUTHORIZING_OPEN_BROWSER_Y,
                        buttonWidth, buttonHeight, AccountSignInCopy.OPEN_BROWSER,
                        button -> session.openBrowser());
                addButton(buttonX, AccountSignInLayout.AUTHORIZING_COPY_CODE_Y, buttonWidth, buttonHeight,
                        AccountSignInCopy.COPY_CODE, button -> session.copyCode());
                Button copyLink = addButton(buttonX, AccountSignInLayout.AUTHORIZING_COPY_LINK_Y,
                        buttonWidth, buttonHeight, AccountSignInCopy.COPY_LINK,
                        button -> session.copyLink());
                addButton(buttonX, AccountSignInLayout.AUTHORIZING_CANCEL_Y, buttonWidth, buttonHeight,
                        AccountSignInCopy.CANCEL, button -> leaveToParent());
                boolean urlsValid = snapshot.verificationUrlsValid();
                openBrowser.active = urlsValid;
                copyLink.active = urlsValid;
            }
            case SUCCESS -> {
                List<AccountSignInLayout.PlacedLine> lines = successLines(snapshot);
                addButton(buttonX, AccountSignInLayout.successDoneY(lines), buttonWidth, buttonHeight,
                        AccountSignInCopy.DONE, button -> leaveToParent());
            }
            case FAILURE -> {
                addButton(buttonX, AccountSignInLayout.FAILURE_START_Y, buttonWidth, buttonHeight,
                        AccountSignInCopy.START, button -> session.startSignIn());
                addButton(buttonX, AccountSignInLayout.FAILURE_BACK_Y, buttonWidth, buttonHeight,
                        AccountSignInCopy.BACK, button -> leaveToParent());
            }
            case SIGNED_IN -> {
                AccountSignInLayout.SignedInLayout layout = signedInLayout(snapshot);
                addButton(buttonX, layout.openAccountY(), buttonWidth, buttonHeight,
                        AccountSignInCopy.OPEN_ACCOUNT_PAGE, button -> session.openAccountPage());
                if (snapshot.tokenInvalid()) {
                    addButton(buttonX, layout.signInAgainY(), buttonWidth, buttonHeight,
                            AccountSignInCopy.SIGN_IN_AGAIN, button -> session.startSignIn());
                }
                addButton(buttonX, layout.signOutY(), buttonWidth, buttonHeight,
                        AccountSignInCopy.SIGN_OUT, button -> session.signOut());
                addButton(buttonX, layout.backY(), buttonWidth, buttonHeight,
                        AccountSignInCopy.BACK, button -> leaveToParent());
            }
        }
    }

    private Button addButton(
            int x, int y, int width, int height, String key, Button.OnPress onPress) {
        Button button = Button.builder(Component.translatable(key), onPress)
                .bounds(x, y, width, height)
                .build();
        addRenderableWidget(button);
        return button;
    }

    private void drawView(GuiGraphics graphics, AccountSignInSnapshot snapshot) {
        switch (snapshot.view()) {
            case SIGNED_OUT -> drawLines(graphics, signedOutLines(), 0xE0E0E0);
            case STARTING -> graphics.drawCenteredString(this.font,
                    Component.translatable(AccountSignInCopy.STARTING),
                    this.width / 2, AccountSignInLayout.STARTING_STATUS_Y, 0xE0E0E0);
            case AUTHORIZING -> drawAuthorizing(graphics, snapshot);
            case SUCCESS -> drawLines(graphics, successLines(snapshot), 0xE0E0E0);
            case FAILURE -> drawLines(graphics, AccountSignInLayout.wrap(failureText(snapshot))
                    .stream()
                    .map(line -> new AccountSignInLayout.PlacedLine(line, 0))
                    .toList(), 0xE0E0E0);
            case SIGNED_IN -> {
                AccountSignInLayout.SignedInLayout layout = signedInLayout(snapshot);
                drawLines(graphics, layout.lines(), 0xE0E0E0);
                drawLines(graphics, layout.helpLines(), 0xE0E0E0);
            }
        }
    }

    private void drawAuthorizing(GuiGraphics graphics, AccountSignInSnapshot snapshot) {
        graphics.drawCenteredString(this.font, Component.translatable(AccountSignInCopy.ENTER_CODE),
                this.width / 2, AccountSignInLayout.AUTHORIZING_PROMPT_Y, 0xE0E0E0);
        String code = snapshot.userCode() == null ? "" : snapshot.userCode();
        graphics.pose().pushPose();
        graphics.pose().translate(this.width / 2.0F, AccountSignInLayout.AUTHORIZING_CODE_Y, 0.0F);
        graphics.pose().scale(AccountSignInLayout.USER_CODE_SCALE, AccountSignInLayout.USER_CODE_SCALE, 1.0F);
        graphics.drawCenteredString(this.font, code, 0, 0, 0xFFFFFF);
        graphics.pose().popPose();
        graphics.drawCenteredString(this.font,
                Component.translatable(AccountSignInCopy.EXPIRES, snapshot.expiresText()),
                this.width / 2, AccountSignInLayout.AUTHORIZING_EXPIRES_Y, 0xE0E0E0);
        graphics.drawCenteredString(this.font, authorizingStatus(snapshot),
                this.width / 2, AccountSignInLayout.AUTHORIZING_STATUS_Y, 0xE0E0E0);
    }

    private void drawLines(GuiGraphics graphics, List<AccountSignInLayout.PlacedLine> lines, int color) {
        int failureY = AccountSignInLayout.FAILURE_MESSAGE_Y;
        for (AccountSignInLayout.PlacedLine line : lines) {
            int y = line.y() == 0 ? failureY : line.y();
            graphics.drawCenteredString(this.font, line.text(), this.width / 2, y, color);
            if (line.y() == 0) {
                failureY += AccountSignInLayout.LINE_HEIGHT;
            }
        }
    }

    private List<AccountSignInLayout.PlacedLine> signedOutLines() {
        String hostedOnly = session.snapshot().hostedMode() ? "" : lang(AccountSignInCopy.HOSTED_ONLY);
        String notice = AccountSignInSession.SIGNED_OUT_NOTICE.equals(session.snapshot().statusText())
                ? lang(AccountSignInCopy.SIGNED_OUT)
                : "";
        return AccountSignInLayout.signedOutLines(
                notice,
                lang(AccountSignInCopy.SIGNED_OUT_INTRO),
                lang(AccountSignInCopy.SIGNED_OUT_BYOK),
                lang(AccountSignInCopy.SIGNED_OUT_BYOK_REST),
                hostedOnly);
    }

    private AccountSignInLayout.SignedInLayout signedInLayout(AccountSignInSnapshot snapshot) {
        String hostedOnly = snapshot.hostedMode() ? "" : lang(AccountSignInCopy.HOSTED_ONLY);
        return AccountSignInLayout.signedIn(
                lang(AccountSignInCopy.LINKED),
                signedInStatus(snapshot),
                lang(AccountSignInCopy.ACCOUNT_PAGE_HELP),
                hostedOnly,
                snapshot.tokenInvalid());
    }

    private List<AccountSignInLayout.PlacedLine> successLines(AccountSignInSnapshot snapshot) {
        if (!snapshot.saveFailureReason().isBlank()) {
            return AccountSignInLayout.successLines(
                    lang(AccountSignInCopy.SAVE_FAILED), snapshot.saveFailureReason());
        }
        String tier = snapshot.statusText().isBlank() ? "" : signedInStatus(snapshot);
        return AccountSignInLayout.successLines(lang(AccountSignInCopy.SUCCESS), tier);
    }

    private String signedInStatus(AccountSignInSnapshot snapshot) {
        if (snapshot.tokenInvalid()
                || AccountSignInSession.TOKEN_INVALID.equals(snapshot.statusText())) {
            return lang(AccountSignInCopy.TOKEN_INVALID);
        }
        if (AccountSignInSession.ACCOUNT_FREE.equals(snapshot.statusText())) {
            return lang(AccountSignInCopy.TIER_FREE);
        }
        if (AccountSignInSession.ACCOUNT_LIBRARY_PASS.equals(snapshot.statusText())) {
            return lang(AccountSignInCopy.TIER_LIBRARY_PASS);
        }
        return lang(AccountSignInCopy.STATUS_UNAVAILABLE);
    }

    private String authorizingStatus(AccountSignInSnapshot snapshot) {
        String status = snapshot.statusText();
        if ("Slowing down...".equals(status)) {
            return lang(AccountSignInCopy.SLOWING_DOWN);
        }
        if ("Too many attempts. Trying again shortly...".equals(status)) {
            return lang(AccountSignInCopy.POLL_RATE_LIMITED);
        }
        if ("The sign-in link could not be verified.".equals(status)) {
            return lang(AccountSignInCopy.LINK_UNVERIFIED);
        }
        if ("Could not open a browser. Use Copy Link instead.".equals(status)) {
            return lang(AccountSignInCopy.BROWSER_FAILED);
        }
        return lang(AccountSignInCopy.WAITING);
    }

    private String failureText(AccountSignInSnapshot snapshot) {
        String text = snapshot.failureText();
        if ("The code expired. Start sign-in again.".equals(text)) {
            return lang(AccountSignInCopy.EXPIRED);
        }
        if ("Sign-in was denied in the browser.".equals(text)) {
            return lang(AccountSignInCopy.DENIED);
        }
        if ("Too many sign-in attempts. Try again later.".equals(text)) {
            return lang(AccountSignInCopy.START_RATE_LIMITED);
        }
        return lang(AccountSignInCopy.UNREACHABLE);
    }

    private String lang(String key) {
        return Component.translatable(key).getString();
    }

    private void leaveToParent() {
        session.cancel();
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    private static SessionBundle createDefaultSession() {
        RemoteHttpTransport transport = new RemoteHttpTransport();
        MusicSystemManager manager = AImbientMusic.getSystemManager();
        IConfigurationManager config = manager == null ? null : manager.getConfigManager();
        ConnectionConfig connection = ConnectionConfig.load(config);
        URI serverUrl = connection.serverUrl().orElse(HostAllowlist.DEFAULT_SERVER_URL);
        boolean hosted = connection.mode() == ConnectionMode.HOSTED;
        AccountSignInSession session = new AccountSignInSession(
                transport,
                serverUrl,
                System::nanoTime,
                Path.of(ConfigFolderOpener.CONFIG_DIRECTORY),
                hosted,
                true,
                AccountSignInScreen::openUri,
                AccountSignInScreen::copyClipboard,
                AccountSignInScreen::reloadHostedCredentials);
        session.useHostedAccount(AccountSignInScreen::liveHostedAccount);
        return new SessionBundle(transport, session);
    }

    private static HostedAccountSnapshot liveHostedAccount() {
        MusicSystemManager manager = AImbientMusic.getSystemManager();
        if (manager == null || manager.isShutdown()) {
            return HostedAccountSnapshot.unauthenticated();
        }
        return manager.hostedAccountSnapshot();
    }

    private static void reloadHostedCredentials() {
        MusicSystemManager manager = AImbientMusic.getSystemManager();
        if (manager != null && !manager.isShutdown()) {
            manager.reloadHostedCredentials();
        }
    }

    private static boolean openUri(URI uri) {
        try {
            Util.getPlatform().openUri(uri);
            return true;
        } catch (RuntimeException failure) {
            AImbientMusic.LOGGER.debug("Could not open a browser");
            return false;
        }
    }

    private static void copyClipboard(String text) {
        if (text != null) {
            net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(text);
        }
    }

    record SessionBundle(RemoteHttpTransport transport, AccountSignInSession session) {
    }
}

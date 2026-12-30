package me.loongly.mods.uncraftingtable.desktop;

import me.loongly.mods.uncraftingtable.desktop.utils.browse.BrowseUrlHandler;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;

/**
 * Entry point used when the mod jar is launched directly (double-click / java -jar).
 * Same pattern as Sodium Chinese Localization Package's LaunchWarn: tell the player this
 * is a Minecraft mod, not an executable, and link to the installation wiki.
 */
public class LaunchWarn {

    private static final String HELP_URL = "https://github.com/Long-Zixuan/Uncrafting-Table/wiki";

    private static final String WINDOW_TITLE = "Uncrafting Table (拆解台)";

    private static final String FALLBACK_MESSAGE = """
            You have tried to launch Uncrafting Table (a Minecraft mod) directly, but it is not an executable program or mod installer. Instead,
            you must install NeoForge Loader for Minecraft, and then place this file in your mods directory.


            看起来你试图直接运行拆解台（Uncrafting Table）模组，但它并不是一个可执行程序或模组安装器。你需要安装 NeoForge 加载器，然后将这个文件放到你的 mods 文件夹中。
            如果这是你第一次使用 NeoForge 加载器安装模组，那么可以访问下面的网址寻求帮助：
            """ + HELP_URL;

    private static final String RICH_MESSAGE =
            "<html><body>"
                    + "<p style='width: 600px; padding: 0 0 8px 0;'>"
                    + "You have tried to launch Uncrafting Table (a Minecraft mod) directly, but it is not an executable program or mod installer. Instead, "
                    + "you must install NeoForge Loader for Minecraft, and then place this file in your mods directory."
                    + "</p>"
                    + "<p style='width: 600px; padding: 0 0 8px 0;'>"
                    + "If this is your first time installing mods with NeoForge Loader, click the \"Help\" button for an installation guide."
                    + "</p>"
                    + "<p style='width: 600px; padding: 0 0 8px 0;'>"
                    + "<br>看起来你试图直接运行拆解台（Uncrafting Table）模组，但它并不是一个可执行程序或模组安装器。你需要安装 NeoForge 加载器，然后将这个文件放到你的 mods 文件夹中。"
                    + "</p>"
                    + "<p style='width: 600px; padding: 0 0 8px 0;'>"
                    + "如果这是你第一次使用 NeoForge 加载器安装模组，点击 \"Help\" 按钮以查看安装说明。"
                    + "</p>"
                    + "</body></html>";

    private static final String OPENED_HELP_PAGE_MESSAGE = """
            The help page has been opened. If the page cannot load, please check your network connection or try using a VPN.
            已经打开帮助页面,如果页面无法加载请检查网络连接或使用VPN后尝试。""";

    private static final String FAILED_TO_BROWSE_MESSAGE =
            "<html><body>"
                    + "<p style='width: 400px; padding: 0 0 8px 0;'>"
                    + "Failed to open the default browser! Your system may be misconfigured. Please open the URL <i>"
                    + HELP_URL
                    + "</i> manually."
                    + "<br><br>无法在您的计算机中打开浏览器！您的系统可能被错误配置。请手动打开 <i>"
                    + HELP_URL
                    + "</i>"
                    + "</p>"
                    + "</body></html>";

    public static void main(String[] args) {
        if (GraphicsEnvironment.isHeadless()) {
            System.err.println(FALLBACK_MESSAGE);
        } else {
            showGraphicalError();
        }
    }

    private static void showGraphicalError() {
        trySetSystemLookAndFeel();
        trySetSystemFontPreferences();

        BrowseUrlHandler browseUrlHandler = BrowseUrlHandler.createImplementation();
        if (browseUrlHandler != null) {
            showRichGraphicalDialog(browseUrlHandler);
        } else {
            showFallbackGraphicalDialog();
        }

        System.exit(0);
    }

    private static void showRichGraphicalDialog(BrowseUrlHandler browseUrlHandler) {
        Image iconImg = Toolkit.getDefaultToolkit().getImage(LaunchWarn.class.getResource("/icon.png"));
        Icon iconImage = new ImageIcon(iconImg);
        int selectedOption = showDialogBox(RICH_MESSAGE, WINDOW_TITLE, JOptionPane.YES_NO_OPTION,
                JOptionPane.INFORMATION_MESSAGE, new String[]{"Help", "Close"}, JOptionPane.YES_OPTION, iconImage);

        if (selectedOption == JOptionPane.YES_OPTION) {
            log("Opening URL: " + HELP_URL);
            try {
                browseUrlHandler.browseTo(HELP_URL);
                showDialogBox(OPENED_HELP_PAGE_MESSAGE, WINDOW_TITLE, JOptionPane.DEFAULT_OPTION,
                        JOptionPane.INFORMATION_MESSAGE, null, JOptionPane.DEFAULT_OPTION, null);
            } catch (IOException e) {
                log("Failed to open default web browser!", e);
                showDialogBox(FAILED_TO_BROWSE_MESSAGE, WINDOW_TITLE, JOptionPane.DEFAULT_OPTION,
                        JOptionPane.WARNING_MESSAGE, null, JOptionPane.DEFAULT_OPTION, null);
            }
        }
    }

    private static void showFallbackGraphicalDialog() {
        showDialogBox(FALLBACK_MESSAGE, WINDOW_TITLE, JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, null, null);
    }

    private static int showDialogBox(String message, String title, int optionType, int messageType,
                                     String[] options, Object initialValue, Icon icon) {
        JOptionPane pane = new JOptionPane(message, messageType, optionType, icon, options, initialValue);

        JDialog dialog = pane.createDialog(title);
        Image iconImg = Toolkit.getDefaultToolkit().getImage(LaunchWarn.class.getResource("/icon.png"));
        dialog.setIconImage(iconImg);
        dialog.setVisible(true);

        Object selectedValue = pane.getValue();

        if (selectedValue == null) {
            return JOptionPane.CLOSED_OPTION;
        }

        if (options == null) {
            if (selectedValue instanceof Integer) {
                return (Integer) selectedValue;
            }
            return JOptionPane.CLOSED_OPTION;
        }

        for (int counter = 0; counter < options.length; counter++) {
            String option = options[counter];
            if (option.equals(selectedValue)) {
                return counter;
            }
        }

        return JOptionPane.CLOSED_OPTION;
    }

    private static void trySetSystemLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (ReflectiveOperationException | UnsupportedLookAndFeelException ignored) {
            // ignored
        }
    }

    private static void trySetSystemFontPreferences() {
        System.setProperty("awt.useSystemAAFontSettings", "on");
    }

    private static void log(String message) {
        System.err.println(message);
    }

    private static void log(String message, Throwable exception) {
        System.err.println(message);
        exception.printStackTrace(System.err);
    }
}

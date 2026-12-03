package com.stillhere.archive.data;

import java.util.List;

/**
 * StillHere's terms of use. They are shown before first use and from Settings → About. Raising
 * {@link #VERSION} asks every user to accept the new text before the archive opens or capture resumes.
 */
public final class Terms {
    public static final int VERSION = 1;
    public static final String EFFECTIVE = "December 2026";
    public static final String CONSENT = "I will use StillHere only on my own device, and I agree to these terms.";

    public record Section(String title, String body) {}

    public static final List<Section> SECTIONS = List.of(
        new Section("What StillHere does",
            "StillHere keeps a private copy of WhatsApp and WhatsApp Business messages that arrive as notifications "
                + "on this phone. It reads only those notifications and, if you choose to link it, WhatsApp’s media "
                + "folder. Everything is encrypted and stays on this phone. StillHere has no internet access and "
                + "sends nothing anywhere."),
        new Section("Your own device only",
            "Install and use StillHere only on a device that you own and use yourself. Installing it on another "
                + "person’s device, or using it to monitor anyone without their knowledge and consent, is prohibited "
                + "and may be a criminal offense."),
        new Section("Respect the people who message you",
            "Saved messages contain other people’s words and personal information. Keep them for your own "
                + "reference. You are solely responsible for how you use, share, or disclose saved content, including "
                + "messages the sender later deleted, and for complying with privacy and other applicable laws."),
        new Section("Not affiliated with WhatsApp",
            "StillHere is an independent app. It is not affiliated with, endorsed by, or sponsored by WhatsApp LLC "
                + "or Meta Platforms, Inc. WhatsApp is a trademark of WhatsApp LLC. Your use of WhatsApp remains "
                + "subject to WhatsApp’s own terms."),
        new Section("Provided as is",
            "StillHere is free and provided “as is”, without warranties of any kind. It may miss messages or "
                + "attachments, and saved copies can be lost, for example when the app is uninstalled. To the extent "
                + "permitted by law, the developer is not liable for any loss or damage arising from its use."),
        new Section("Changes to these terms",
            "If these terms change, StillHere will ask you to review and accept them again before you continue."));

    private Terms() {}
}

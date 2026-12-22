package de.blockbeat.mc;

import de.blockbeat.core.Player;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatClientApi;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.audiochannel.ClientStaticAudioChannel;
import de.maxhenkel.voicechat.api.events.ClientVoicechatConnectionEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MergeClientSoundEvent;

import java.util.UUID;

/** Verbindung zu Simple Voice Chat. */
public class VoicePlugin implements VoicechatPlugin {
    static volatile VoicechatApi api;
    private ClientStaticAudioChannel ownChannel;

    @Override
    public String getPluginId() {
        return "blockbeat";
    }

    @Override
    public void initialize(VoicechatApi voicechatApi) {
        api = voicechatApi;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(ClientVoicechatConnectionEvent.class, event -> ownChannel = null);
        registration.registerEvent(MergeClientSoundEvent.class, this::onMicrophone);
    }

    private void onMicrophone(MergeClientSoundEvent event) {
        Player player = BlockBeatClient.player;
        if (player == null) return;
        short[] frame = player.nextFrame();
        if (frame == null) return;

        float others = BlockBeatClient.library.data.volumeOthers;
        if (others > 0) event.mergeAudio(Player.scaled(frame, others));

        float self = BlockBeatClient.library.data.volumeSelf;
        if (self > 0) {
            if (ownChannel == null) {
                VoicechatClientApi client = event.getVoicechat();
                ownChannel = client.createStaticAudioChannel(UUID.randomUUID());
            }
            ownChannel.play(Player.scaled(frame, self));
        }
    }
}

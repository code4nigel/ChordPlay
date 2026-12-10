package com.music.bitchord.playback

import androidx.media3.common.Player
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackServiceControllerPolicyTest {

    @Test
    fun basicExternalCommandsAllowTransportAndReadOnlyMetadata() {
        val commands = PlaybackService.BASIC_EXTERNAL_PLAYER_COMMAND_IDS

        assertTrue(Player.COMMAND_PLAY_PAUSE in commands)
        assertTrue(Player.COMMAND_STOP in commands)
        assertTrue(Player.COMMAND_SEEK_TO_PREVIOUS in commands)
        assertTrue(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM in commands)
        assertTrue(Player.COMMAND_SEEK_TO_NEXT in commands)
        assertTrue(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM in commands)
        assertTrue(Player.COMMAND_SEEK_BACK in commands)
        assertTrue(Player.COMMAND_SEEK_FORWARD in commands)
        assertTrue(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM in commands)
        assertTrue(Player.COMMAND_SEEK_TO_DEFAULT_POSITION in commands)
        assertTrue(Player.COMMAND_GET_CURRENT_MEDIA_ITEM in commands)
        assertTrue(Player.COMMAND_GET_METADATA in commands)
        assertTrue(Player.COMMAND_GET_TIMELINE in commands)
        assertTrue(Player.COMMAND_GET_AUDIO_ATTRIBUTES in commands)
        assertTrue(Player.COMMAND_GET_VOLUME in commands)
        assertTrue(Player.COMMAND_GET_DEVICE_VOLUME in commands)
        assertTrue(Player.COMMAND_GET_TRACKS in commands)
    }

    @Test
    fun basicExternalCommandsDenyQueueAndPlaybackStateMutation() {
        val commands = PlaybackService.BASIC_EXTERNAL_PLAYER_COMMAND_IDS

        assertFalse(Player.COMMAND_SET_MEDIA_ITEM in commands)
        assertFalse(Player.COMMAND_CHANGE_MEDIA_ITEMS in commands)
        assertFalse(Player.COMMAND_SET_SHUFFLE_MODE in commands)
        assertFalse(Player.COMMAND_SET_REPEAT_MODE in commands)
        assertFalse(Player.COMMAND_SET_PLAYLIST_METADATA in commands)
    }
}

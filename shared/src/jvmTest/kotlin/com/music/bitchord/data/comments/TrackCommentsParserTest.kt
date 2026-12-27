/*
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.data.comments

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrackCommentsParserTest {

    private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private fun thread(key: String, withReplies: Boolean = true) = """
        { "commentThreadRenderer": {
          "commentViewModel": { "commentViewModel": { "commentKey": "$key" } }
          ${if (withReplies) """, "replies": { "commentRepliesRenderer": { "contents": [ { "continuationItemRenderer": {
            "continuationEndpoint": { "continuationCommand": { "token": "REPLIES-$key" } }
          } } ] } }""" else ""}
        } }
    """

    private fun replyItem(key: String) = """
        { "commentViewModel": { "commentKey": "$key" } }
    """

    private fun payload(
        key: String,
        text: String,
        likes: String = "250K",
        replies: String = "772",
        level: Int = 0,
        creator: Boolean = false,
        author: String = "@listener",
    ) = """
        { "payload": { "commentEntityPayload": {
          "key": "$key",
          "properties": {
            "commentId": "id-$key",
            "content": { "content": "$text" },
            "publishedTime": "2 years ago",
            "replyLevel": $level
          },
          "author": {
            "displayName": "$author",
            "avatarThumbnailUrl": "https://yt3.ggpht.com/$key",
            "isCreator": $creator
          },
          "toolbar": {
            "likeCountNotliked": "$likes",
            "replyCount": "$replies"
          }
        } } }
    """

    private fun watchWithToken(token: String) = json(
        """
        { "contents": { "twoColumnWatchNextResults": { "results": { "results": { "contents": [
          { "itemSectionRenderer": { "sectionIdentifier": "related", "contents": [ { "continuationItemRenderer": {
            "continuationEndpoint": { "continuationCommand": { "token": "RELATED_TOKEN" } }
          } } ] } },
          { "itemSectionRenderer": { "sectionIdentifier": "comment-item-section", "contents": [ { "continuationItemRenderer": {
            "continuationEndpoint": { "continuationCommand": { "token": "$token" } }
          } } ] } }
        ] } } } } }
        """,
    )

    @Test
    fun startToken_readsOnlyCommentSectionToken() {
        val watch = watchWithToken("COMMENTS_START")
        assertEquals("COMMENTS_START", TrackCommentsParser.startToken(watch))
        assertNull(TrackCommentsParser.startToken(json("""{ "contents": {} }""")))
    }

    @Test
    fun watchEngagement_parsesLikeAndCommentCounts() {
        val watch = json(
            """
            {
              "contents": {
                "twoColumnWatchNextResults": {
                  "results": {
                    "results": {
                      "contents": [
                        {
                          "videoPrimaryInfoRenderer": {
                            "videoActions": {
                              "menuRenderer": {
                                "topLevelButtons": [
                                  {
                                    "segmentedLikeDislikeButtonViewModel": {
                                      "likeButtonViewModel": {
                                        "likeButtonViewModel": {
                                          "toggleButtonViewModel": {
                                            "toggleButtonViewModel": {
                                              "defaultButtonViewModel": {
                                                "buttonViewModel": {
                                                  "title": "1.4M"
                                                }
                                              }
                                            }
                                          }
                                        }
                                      }
                                    }
                                  }
                                ]
                              }
                            }
                          }
                        },
                        {
                          "commentsEntryPointHeaderRenderer": {
                            "commentCount": { "simpleText": "24,510" }
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
            """,
        )

        assertEquals("1.4M", TrackCommentsParser.watchLikeCount(watch))
        assertEquals("24K", TrackCommentsParser.watchCommentCount(watch))
    }

    @Test
    fun watchLikeCount_supportsLegacyRendererAndHandlesMissing() {
        val legacy = json(
            """
            {
              "segmentedLikeDislikeButtonRenderer": {
                "likeButton": {
                  "toggleButtonRenderer": {
                    "defaultText": { "simpleText": "842K" }
                  }
                }
              }
            }
            """,
        )
        assertEquals("842K", TrackCommentsParser.watchLikeCount(legacy))
        assertNull(TrackCommentsParser.watchLikeCount(json("""{ "contents": {} }""")))
    }

    @Test
    fun firstPage_preservesOrderCountsCreatorAndReplyTokens() {
        val response = json(
            """
            { "onResponseReceivedEndpoints": [
              { "reloadContinuationItemsCommand": { "slot": "RELOAD_CONTINUATION_SLOT_HEADER", "continuationItems": [
                { "commentsHeaderRenderer": { "countText": { "runs": [ { "text": "10,644,156" }, { "text": " Comments" } ] } } }
              ] } },
              { "reloadContinuationItemsCommand": { "slot": "RELOAD_CONTINUATION_SLOT_BODY", "continuationItems": [
                ${thread("k2", withReplies = true)},
                ${thread("k1", withReplies = false)},
                { "continuationItemRenderer": { "continuationEndpoint": { "continuationCommand": { "token": "PAGE_2" } } } }
              ] } }
            ],
            "frameworkUpdates": { "entityBatchUpdate": { "mutations": [
              ${payload("k1", "second row", likes = " ", replies = "0", author = "@quiet")},
              ${payload("k2", "  top row at 1:42  ", creator = true, author = "@artist")}
            ] } } }
            """,
        )

        val page = TrackCommentsParser.page(response, sourceVideoId = "abcdefghijk")
        assertEquals(listOf("top row at 1:42", "second row"), page.comments.map { it.text })
        assertEquals("PAGE_2", page.continuation)
        assertEquals("10,644,156", page.total)
        assertEquals("abcdefghijk", page.sourceVideoId)
        assertFalse(page.fromMusicVideo)
        assertFalse(page.commentsOff)

        val first = page.comments[0]
        assertEquals("id-k2", first.id)
        assertEquals("@artist", first.author)
        assertEquals("https://yt3.ggpht.com/k2", first.avatarUrl)
        assertEquals("2 years ago", first.published)
        assertEquals("250K", first.likes)
        assertEquals("772", first.replies)
        assertTrue(first.byCreator)
        assertEquals("REPLIES-k2", first.repliesToken)

        val second = page.comments[1]
        assertNull(second.likes)
        assertNull(second.replies)
        assertNull(second.repliesToken)
        assertFalse(second.byCreator)
    }

    @Test
    fun continuationPage_appendsAndHandlesLastPage() {
        val response = json(
            """
            { "onResponseReceivedEndpoints": [
              { "appendContinuationItemsAction": { "continuationItems": [
                ${thread("k3")},
                ${thread("k3")}
              ] } }
            ],
            "frameworkUpdates": { "entityBatchUpdate": { "mutations": [
              ${payload("k3", "third comment")},
              ${payload("r1", "nested reply not listed", level = 1)}
            ] } } }
            """,
        )
        val page = TrackCommentsParser.page(response, sourceVideoId = "abcdefghijk")
        assertEquals(listOf("third comment"), page.comments.map { it.text })
        assertNull(page.continuation)
        assertNull(page.total)
    }

    @Test
    fun replyPage_parsesFlatCommentViewModelsAndContinuation() {
        val response = json(
            """
            { "onResponseReceivedEndpoints": [
              { "appendContinuationItemsAction": { "continuationItems": [
                ${replyItem("r1")},
                ${replyItem("r2")},
                { "continuationItemRenderer": { "continuationEndpoint": { "continuationCommand": { "token": "MORE_REPLIES" } } } }
              ] } }
            ],
            "frameworkUpdates": { "entityBatchUpdate": { "mutations": [
              ${payload("r1", "first reply", level = 1, likes = "12", replies = "0")},
              ${payload("r2", "second reply", level = 1, likes = "3", replies = "0")}
            ] } } }
            """,
        )
        val page = TrackCommentsParser.page(response, sourceVideoId = "abcdefghijk")
        assertEquals(listOf("first reply", "second reply"), page.comments.map { it.text })
        assertEquals("MORE_REPLIES", page.continuation)
    }

    @Test
    fun hasDisabledMessage_detectsCommentsTurnedOff() {
        val watch = json(
            """
            { "contents": { "twoColumnWatchNextResults": { "results": { "results": { "contents": [
              { "itemSectionRenderer": { "contents": [
                { "messageRenderer": { "text": { "runs": [ { "text": "Comments are turned off. " } ] } } }
              ] } }
            ] } } } } }
            """,
        )
        assertTrue(TrackCommentsParser.hasDisabledMessage(watch))
        assertNull(TrackCommentsParser.startToken(watch))
    }

    @Test
    fun loader_fallsBackToMusicVideoWhenPrimaryCommentsAreOff() = runBlocking {
        val audioId = "AUDIO123456"
        val videoId = "VIDEO123456"
        val calls = mutableListOf<String>()
        val fakeClient = object : TrackCommentsClient {
            override suspend fun fetchWatch(videoId: String): JsonObject {
                calls += "watch:$videoId"
                return if (videoId == audioId) {
                    json("""{ "contents": {} }""")
                } else {
                    watchWithToken("MV_START")
                }
            }

            override suspend fun fetchContinuation(token: String): JsonObject {
                calls += "cont:$token"
                return json(
                    """
                    { "onResponseReceivedEndpoints": [
                      { "reloadContinuationItemsCommand": { "continuationItems": [
                        { "commentsHeaderRenderer": { "countText": { "simpleText": "4,210 comments" } } },
                        ${thread("mv1")}
                      ] } }
                    ],
                    "frameworkUpdates": { "entityBatchUpdate": { "mutations": [
                      ${payload("mv1", "official video slaps at 0:58")}
                    ] } } }
                    """,
                )
            }
        }
        val loader = TrackCommentsLoader(
            client = fakeClient,
            resolveFallbackVideoId = { requested ->
                assertEquals(audioId, requested)
                videoId
            },
        )

        val result = loader.loadFirstPage(audioId)
        val loaded = assertIs<TrackCommentResult.Loaded>(result)
        assertTrue(loaded.page.fromMusicVideo)
        assertEquals(videoId, loaded.page.sourceVideoId)
        assertEquals("4,210", loaded.page.total)
        assertEquals(listOf("official video slaps at 0:58"), loaded.page.comments.map { it.text })
        assertEquals(listOf("watch:$audioId", "watch:$videoId", "cont:MV_START"), calls)
    }

    @Test
    fun loader_returnsCommentsOffWhenBothAudioAndFallbackDisabled() = runBlocking {
        val audioId = "AUDIO123456"
        val videoId = "VIDEO123456"
        val fakeClient = object : TrackCommentsClient {
            override suspend fun fetchWatch(videoId: String): JsonObject = json("""{ "contents": {} }""")
            override suspend fun fetchContinuation(token: String): JsonObject = error("Should not fetch continuation")
        }
        val loader = TrackCommentsLoader(
            client = fakeClient,
            resolveFallbackVideoId = { videoId },
        )
        val result = loader.loadFirstPage(audioId)
        val off = assertIs<TrackCommentResult.CommentsOff>(result)
        assertEquals(audioId, off.sourceVideoId)
        assertFalse(off.fromMusicVideo)
    }

    @Test
    fun loader_surfacesErrorOnPrimaryFailure() = runBlocking {
        val fakeClient = object : TrackCommentsClient {
            override suspend fun fetchWatch(videoId: String): JsonObject = throw IOException("offline")
            override suspend fun fetchContinuation(token: String): JsonObject = error("unused")
        }
        val loader = TrackCommentsLoader(fakeClient)
        val result = loader.loadFirstPage("AUDIO123456")
        val err = assertIs<TrackCommentResult.Error>(result)
        assertEquals("offline", err.message)
    }

    @Test
    fun formatCompactCommentCount_formatsNumericAndPreformattedCounts() {
        // Matches ChordPlay's compactCount() YouTube style: no decimal once whole >= 10.
        assertEquals("10M", formatCompactCommentCount("10,644,156"))
        assertEquals("4.2K", formatCompactCommentCount("4,210 comments"))
        assertEquals("250K", formatCompactCommentCount("250K"))
        assertEquals("950", formatCompactCommentCount("950"))
        assertNull(formatCompactCommentCount("Comments"))
        assertNull(formatCompactCommentCount("   "))
    }

    @Test
    fun parseCommentTimestamps_extractsValidTimestampsAndSkipsUrlsAndInvalidTimes() {
        val text = "Intro (0:00), drop at 1:42! Check https://example.com/12:34 and finale 1:02:05 or bad 2:99 and range 3:10-3:45"
        val timestamps = parseCommentTimestamps(text)
        assertEquals(
            listOf("0:00", "1:42", "1:02:05", "3:10", "3:45"),
            timestamps.map { it.label },
        )
        assertEquals(
            listOf(0L, 102_000L, 3_725_000L, 190_000L, 225_000L),
            timestamps.map { it.targetMs },
        )
        assertTrue(timestamps.all { text.substring(it.range) == it.label })
    }
}

package com.ytmusic.app

import com.ytmusic.app.data.api.InnerTubeParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {
    @Test
    fun testParseHome() {
        val jsonString = """
            {
              "contents": {
                "singleColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicCarouselShelfRenderer": {
                                  "header": {
                                    "musicCarouselShelfBasicHeaderRenderer": {
                                      "title": { "runs": [ { "text": "Test section" } ] }
                                    }
                                  },
                                  "contents": [
                                    {
                                      "musicTwoRowItemRenderer": {
                                        "title": { "runs": [ { "text": "Test song" } ] },
                                        "subtitle": { "runs": [ { "text": "Test Artist" } ] },
                                        "navigationEndpoint": {
                                          "watchEndpoint": { "videoId": "abc123" }
                                        },
                                        "thumbnailRenderer": {
                                          "musicThumbnailRenderer": {
                                            "thumbnail": {
                                              "thumbnails": [
                                                {
                                                  "url": "https://example.com/a.jpg",
                                                  "width": 100,
                                                  "height": 100
                                                }
                                              ]
                                            }
                                          }
                                        }
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val jsonObj = Json { ignoreUnknownKeys = true }.parseToJsonElement(jsonString) as JsonObject
        val sections = InnerTubeParser.parseHomeSections(jsonObj)

        assert(sections.size == 1)
        assert(sections.first().title == "Test section")
        assert(sections.first().contents.size == 1)
    }

    @Test
    fun parsePlayableStreamsKeepsAudioAndMuxedFallbacks() {
        val jsonString = """
            {
              "streamingData": {
                "adaptiveFormats": [
                  {
                    "mimeType": "audio/webm; codecs=\"opus\"",
                    "url": "https://example.com/audio.webm",
                    "bitrate": 128000,
                    "contentLength": "1000"
                  }
                ],
                "formats": [
                  {
                    "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                    "url": "https://example.com/video.mp4",
                    "bitrate": 220000,
                    "contentLength": "2000",
                    "qualityLabel": "360p"
                  }
                ]
              }
            }
        """.trimIndent()

        val jsonObj = Json { ignoreUnknownKeys = true }.parseToJsonElement(jsonString) as JsonObject
        val candidates = InnerTubeParser.parsePlayableStreamCandidates(jsonObj)

        assertEquals(2, candidates.size)
        assertTrue(candidates.any { it.isAudioOnly && it.mimeType.startsWith("audio/") })
        assertTrue(candidates.any { !it.isAudioOnly && it.qualityLabel == "360p" })
        assertFalse(InnerTubeParser.parseAudioStreamCandidates(jsonObj).any { !it.isAudioOnly })
    }

    @Test
    fun parseHlsManifestFallback() {
        val jsonString = """
            {
              "streamingData": {
                "hlsManifestUrl": "https://example.com/master.m3u8"
              }
            }
        """.trimIndent()

        val jsonObj = Json { ignoreUnknownKeys = true }.parseToJsonElement(jsonString) as JsonObject

        assertEquals("https://example.com/master.m3u8", InnerTubeParser.parseHlsManifestUrl(jsonObj))
    }
}

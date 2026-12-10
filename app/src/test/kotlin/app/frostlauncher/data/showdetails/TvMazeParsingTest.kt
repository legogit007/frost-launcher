package app.frostlauncher.data.showdetails

import com.google.common.truth.Truth.assertThat
import org.json.JSONObject
import org.junit.Test

class TvMazeParsingTest {

    @Test
    fun show_readsDetailsAndCast_fromHtmlSummary() {
        val json = JSONObject(
            """{
              "id":42,"name":"Tulsa King",
              "summary":"<p><b>Tulsa King</b> follows Dwight &amp; his crew.</p><p>Season two.</p>",
              "genres":["Drama","Crime"],
              "premiered":"2022-11-13",
              "runtime":null,"averageRuntime":45,
              "_embedded":{"cast":[
                {"person":{"name":"Sylvester Stallone"}},
                {"person":{"name":"Andrea Savage"}},
                {"person":{"name":"Martin Starr"}},
                {"person":{"name":"Max Casella"}}
              ]}
            }""",
        )
        assertThat(TvMazeParsing.showId(json)).isEqualTo(42)
        assertThat(TvMazeParsing.show(json)).isEqualTo(
            ShowDetails(
                summary = "Tulsa King follows Dwight & his crew.\n\nSeason two.",
                genres = listOf("Drama", "Crime"),
                year = 2022,
                runtimeMinutes = 45,
                cast = listOf("Sylvester Stallone", "Andrea Savage", "Martin Starr"),
                sources = setOf(DetailsSource.TvMaze),
            ),
        )
    }

    @Test
    fun singleSearch_isFuzzy_soTheNameMustMatch() {
        val found = JSONObject("""{"id":1,"name":"Tulsa King"}""")
        assertThat(TvMazeParsing.isNamed(found, "tulsa king")).isTrue()
        assertThat(TvMazeParsing.isNamed(found, "Tulsa")).isFalse()
    }

    @Test
    fun plainText_decodesEscapedEntitiesOnce() {
        assertThat(plainText("<p>Tom &amp;amp; Jerry use &amp;lt;b&amp;gt;</p>"))
            .isEqualTo("Tom &amp; Jerry use &lt;b&gt;")
    }

    @Test
    fun plainText_dropsTagsAndDecodesEntities() {
        assertThat(plainText("<p>A &quot;quote&quot;<br>next &#39;line&#39;</p>"))
            .isEqualTo("A \"quote\"\nnext 'line'")
        assertThat(plainText("<p></p>")).isNull()
    }
}

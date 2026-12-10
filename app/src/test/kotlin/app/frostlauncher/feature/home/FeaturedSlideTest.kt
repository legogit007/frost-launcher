package app.frostlauncher.feature.home

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FeaturedSlideTest {

    private val width = 1920f

    @Test
    fun nextShow_startsOffTheRightEdge_andEndsCoveringTheScreen() {
        val start = slideFrame(progress = 0f, direction = 1, width = width)
        assertThat(start.edge).isEqualTo(width)
        assertThat(start.incomingContentShift).isEqualTo(width)
        assertThat(start.outgoingArtShift).isWithin(0f).of(0f)
        assertThat(start.outgoingContentShift).isWithin(0f).of(0f)

        val end = slideFrame(progress = 1f, direction = 1, width = width)
        assertThat(end.edge).isWithin(0f).of(0f)
        assertThat(end.incomingArtShift).isWithin(0f).of(0f)
        assertThat(end.incomingContentShift).isWithin(0f).of(0f)
    }

    @Test
    fun previousShow_comesFromTheLeft() {
        val start = slideFrame(progress = 0f, direction = -1, width = width)
        assertThat(start.edge).isWithin(0f).of(0f)
        assertThat(start.incomingContentShift).isEqualTo(-width)

        val end = slideFrame(progress = 1f, direction = -1, width = width)
        assertThat(end.edge).isEqualTo(width)
        assertThat(end.incomingContentShift).isWithin(0f).of(0f)
    }

    @Test
    fun midway_incomingArtMovesLessThanItsEdge_andOutgoingDriftsTheOtherWay() {
        val frame = slideFrame(progress = 0.5f, direction = 1, width = width)
        val edgeTravelLeft = width - frame.edge
        assertThat(frame.incomingArtShift).isGreaterThan(0f)
        assertThat(frame.incomingArtShift).isLessThan(frame.incomingContentShift)
        assertThat(frame.incomingContentShift).isEqualTo(width - edgeTravelLeft)
        assertThat(frame.outgoingArtShift).isLessThan(0f)
        assertThat(frame.outgoingContentShift).isLessThan(frame.outgoingArtShift)
    }

    @Test
    fun progressOutsideTheSlide_isClamped() {
        assertThat(slideFrame(progress = 1.4f, direction = 1, width = width))
            .isEqualTo(slideFrame(progress = 1f, direction = 1, width = width))
        assertThat(slideFrame(progress = -0.2f, direction = -1, width = width))
            .isEqualTo(slideFrame(progress = 0f, direction = -1, width = width))
    }
}

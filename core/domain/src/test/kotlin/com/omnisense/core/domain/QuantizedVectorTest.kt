package com.omnisense.core.domain

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.abs

class QuantizedVectorTest {

    @Test
    fun int8QuantizationPreservesCosineSimilarityWithinTightTolerance() {
        val a = floatArrayOf(0.8f, 0.2f, -0.5f, 0.1f, 0.4f, -0.3f)
        val b = floatArrayOf(0.75f, 0.25f, -0.45f, 0.12f, 0.35f, -0.28f)
        val c = floatArrayOf(-0.8f, -0.2f, 0.5f, -0.1f, -0.4f, 0.3f)

        val qB = QuantizedVectorMath.quantizeInt8(b)
        val qC = QuantizedVectorMath.quantizeInt8(c)
        val normA = QuantizedVectorMath.l2Normalize(a)

        val simAB = QuantizedVectorMath.cosineSimilarity(normA, qB.data, qB.scale)
        val simAC = QuantizedVectorMath.cosineSimilarity(normA, qC.data, qC.scale)

        assertThat(simAB).isGreaterThan(0.98f)
        assertThat(simAC).isLessThan(-0.98f)
        assertThat(abs(simAB - 1f)).isLessThan(0.02f)
    }

    @Test
    fun topKSortsDescendingAndHandlesZeroAndMismatchedVectors() {
        val q = floatArrayOf(1f, 0f, 0f, 0f)
        val best = QuantizedVectorMath.quantizeInt8(floatArrayOf(0.9f, 0.1f, 0f, 0f))
        val second = QuantizedVectorMath.quantizeInt8(floatArrayOf(0.5f, 0.5f, 0f, 0f))
        val orth = QuantizedVectorMath.quantizeInt8(floatArrayOf(0f, 1f, 0f, 0f))
        val wrongDim = QuantizedVectorMath.quantizeInt8(floatArrayOf(1f, 0f))

        val ranked = QuantizedVectorMath.topK(
            query = q,
            candidates = listOf(
                Triple("second", second.data, second.scale),
                Triple("orth", orth.data, orth.scale),
                Triple("best", best.data, best.scale),
                Triple("wrong", wrongDim.data, wrongDim.scale),
            ),
        )
        assertThat(ranked.map { it.first }).containsExactly("best", "second").inOrder()
    }
}

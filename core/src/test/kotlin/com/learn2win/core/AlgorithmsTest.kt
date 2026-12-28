package com.learn2win.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** Checked against well-known textbook examples, not against the generators. */
class AlgorithmsTest {
    private fun fd(s: String) = s.split("->").let { Fd(it[0].toSet(), it[1].toSet()) }
    private fun nf(r: String, vararg f: String) = highestNormalForm(r.toSet(), f.map(::fd))

    @Test fun closureAndKeys() {
        val f = listOf(fd("A->B"), fd("A->C"), fd("CG->H"), fd("CG->I"), fd("B->H"))
        assertEquals("ABCGHI".toSet(), closure("AG".toSet(), f))
        assertEquals(listOf("AG".toSet()), candidateKeys("ABCGHI".toSet(), f))
        assertEquals(setOf("AB".toSet(), "AC".toSet()), candidateKeys("ABC".toSet(), listOf(fd("AB->C"), fd("C->B"))).toSet())
    }

    @Test fun normalForms() {
        assertEquals(NormalForm.FIRST, nf("ABCD", "AB->C", "B->D"))
        assertEquals(NormalForm.SECOND, nf("ABC", "A->B", "B->C"))
        assertEquals(NormalForm.THIRD, nf("ABC", "AB->C", "C->B"))
        assertEquals(NormalForm.BCNF, nf("ABC", "A->B", "A->C"))
    }

    @Test fun scheduling() {
        fun wait(j: List<Job>, c: List<Int>) = j.indices.sumOf { c[it] - j[it].arrival - j[it].burst } / j.size.toDouble()
        val s = listOf(Job("1", 0, 24), Job("2", 0, 3), Job("3", 0, 3))
        assertEquals(17.0, wait(s, fcfs(s)))
        assertEquals(17 / 3.0, wait(s, roundRobin(s, 4)), 1e-9)
        val n = listOf(Job("1", 0, 7), Job("2", 2, 4), Job("3", 4, 1), Job("4", 5, 4))
        assertEquals(4.0, wait(n, sjf(n)))
    }

    @Test fun paging() {
        val s = listOf(7, 0, 1, 2, 0, 3, 0, 4, 2, 3, 0, 3, 2, 1, 2, 0, 1, 7, 0, 1)
        assertEquals(15, fifoFaults(s, 3)); assertEquals(12, lruFaults(s, 3))
    }

    @Test fun rotations() {
        fun last(vararg k: Int) = imbalanceAfter(k.fold(null as AvlNode?) { t, x -> bstInsert(t, x) }!!, k.last())
        assertEquals(30 to Rotation.LL, last(30, 20, 10)); assertEquals(10 to Rotation.RR, last(10, 20, 30))
        assertEquals(30 to Rotation.LR, last(30, 10, 20)); assertEquals(10 to Rotation.RL, last(10, 30, 20))
        assertEquals(null, last(20, 10, 30, 40))
        assertEquals(30 to Rotation.RR, last(20, 10, 30, 40, 50))
    }

    @Test fun knapsackAndPaths() {
        val items = listOf(Item("a", 10, 60), Item("b", 20, 100), Item("c", 30, 120))
        assertEquals(220, knapsack(items, 50)); assertEquals(160, greedyByRatio(items, 50)); assertEquals(240.0, fractionalKnapsack(items, 50))
        val d = dijkstra(listOf(Edge('A', 'B', 4), Edge('A', 'C', 1), Edge('C', 'B', 2), Edge('B', 'D', 5)), 'A')
        assertEquals(listOf(0, 1, 3, 8), d.values.map { it.first })
    }
}

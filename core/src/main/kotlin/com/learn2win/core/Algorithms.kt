package com.learn2win.core

import kotlin.math.max

/** The worked algorithms behind the problem generators, kept separate so they can be tested on textbook cases. */

data class Fd(val left: Set<Char>, val right: Set<Char>) {
    override fun toString() = left.sorted().joinToString("") + " → " + right.sorted().joinToString("")
}

fun closure(start: Set<Char>, fds: List<Fd>): Set<Char> {
    var result = start
    while (true) {
        val next = fds.filter { result.containsAll(it.left) }.fold(result) { acc, fd -> acc + fd.right }
        if (next == result) return result
        result = next
    }
}

fun subsets(attributes: Set<Char>): List<Set<Char>> {
    val list = attributes.sorted()
    return (1 until (1 shl list.size)).map { mask -> list.filterIndexed { i, _ -> mask shr i and 1 == 1 }.toSet() }.sortedBy { it.size }
}

fun candidateKeys(relation: Set<Char>, fds: List<Fd>): List<Set<Char>> {
    val keys = mutableListOf<Set<Char>>()
    for (s in subsets(relation)) if (keys.none { s.containsAll(it) } && closure(s, fds) == relation) keys += s
    return keys
}

enum class NormalForm(val title: String) { FIRST("1NF"), SECOND("2NF"), THIRD("3NF"), BCNF("BCNF") }

fun highestNormalForm(relation: Set<Char>, fds: List<Fd>): NormalForm {
    val keys = candidateKeys(relation, fds)
    val prime = keys.flatten().toSet()
    val partial = keys.any { key ->
        subsets(key).filter { it != key }.any { part -> (closure(part, fds) - part).any { it !in prime } }
    }
    if (partial) return NormalForm.FIRST
    val violating = fds.filter { closure(it.left, fds) != relation && (it.right - it.left).isNotEmpty() }
    return when {
        violating.isEmpty() -> NormalForm.BCNF
        violating.all { (it.right - it.left).all { a -> a in prime } } -> NormalForm.THIRD
        else -> NormalForm.SECOND
    }
}

data class Job(val name: String, val arrival: Int, val burst: Int)

/** Completion time of each job, in the order given. */
fun fcfs(jobs: List<Job>) = nonPreemptive(jobs) { it.arrival }
fun sjf(jobs: List<Job>) = nonPreemptive(jobs) { it.burst }

private fun nonPreemptive(jobs: List<Job>, priority: (Job) -> Int): List<Int> {
    val waiting = jobs.toMutableList()
    val done = mutableMapOf<Job, Int>()
    var time = 0
    while (waiting.isNotEmpty()) {
        time = max(time, waiting.minOf { it.arrival })
        val next = waiting.filter { it.arrival <= time }.minWith(compareBy(priority).thenBy { it.arrival })
        time += next.burst
        done[next] = time
        waiting -= next
    }
    return jobs.map(done::getValue)
}

/** Round robin for jobs that all arrive at time 0. */
fun roundRobin(jobs: List<Job>, quantum: Int): List<Int> {
    require(jobs.all { it.arrival == 0 })
    val left = jobs.map { it.burst }.toMutableList()
    val done = MutableList(jobs.size) { 0 }
    var time = 0
    while (left.any { it > 0 }) for (i in jobs.indices) if (left[i] > 0) {
        val run = minOf(quantum, left[i])
        time += run
        left[i] -= run
        if (left[i] == 0) done[i] = time
    }
    return done
}

fun fifoFaults(refs: List<Int>, frames: Int): Int {
    val memory = ArrayDeque<Int>()
    return refs.count { p ->
        (p !in memory).also { fault -> if (fault) { if (memory.size == frames) memory.removeFirst(); memory.addLast(p) } }
    }
}

fun lruFaults(refs: List<Int>, frames: Int): Int {
    val memory = ArrayDeque<Int>()
    return refs.count { p ->
        val fault = !memory.remove(p)
        if (fault && memory.size == frames) memory.removeFirst()
        memory.addLast(p)
        fault
    }
}

enum class Rotation(val title: String) {
    LL("LL case: one right rotation"),
    RR("RR case: one left rotation"),
    LR("LR case: left rotation, then right"),
    RL("RL case: right rotation, then left"),
}

class AvlNode(val key: Int, val left: AvlNode? = null, val right: AvlNode? = null) {
    val height: Int = 1 + max(left?.height ?: 0, right?.height ?: 0)
    val balance get() = (left?.height ?: 0) - (right?.height ?: 0)
}

/** Plain search-tree insertion, without rebalancing. */
fun bstInsert(node: AvlNode?, key: Int): AvlNode = when {
    node == null -> AvlNode(key)
    key < node.key -> AvlNode(node.key, bstInsert(node.left, key), node.right)
    else -> AvlNode(node.key, node.left, bstInsert(node.right, key))
}

/** The lowest unbalanced node after [key] was inserted, with the rotation case, or null when still balanced. */
fun imbalanceAfter(root: AvlNode, key: Int): Pair<Int, Rotation>? {
    var node: AvlNode? = root
    var lowest: AvlNode? = null
    while (node != null && node.key != key) {
        if (node.balance !in -1..1) lowest = node
        node = if (key < node.key) node.left else node.right
    }
    val z = lowest ?: return null
    return z.key to if (key < z.key) {
        if (key < z.left!!.key) Rotation.LL else Rotation.LR
    } else {
        if (key > z.right!!.key) Rotation.RR else Rotation.RL
    }
}

data class Item(val name: String, val weight: Int, val value: Int)

fun knapsack(items: List<Item>, capacity: Int): Int = bestItems(items, capacity).sumOf { it.value }

fun bestItems(items: List<Item>, capacity: Int): List<Item> =
    (0 until (1 shl items.size)).map { mask -> items.filterIndexed { i, _ -> mask shr i and 1 == 1 } }
        .filter { chosen -> chosen.sumOf { it.weight } <= capacity }
        .maxBy { chosen -> chosen.sumOf { it.value } }

fun greedyByRatio(items: List<Item>, capacity: Int): Int {
    var room = capacity
    return items.sortedByDescending { it.value.toDouble() / it.weight }.sumOf { if (it.weight <= room) { room -= it.weight; it.value } else 0 }
}

fun fractionalKnapsack(items: List<Item>, capacity: Int): Double {
    var room = capacity
    return items.sortedByDescending { it.value.toDouble() / it.weight }.sumOf {
        val take = minOf(room, it.weight)
        room -= take
        it.value.toDouble() * take / it.weight
    }
}

data class Edge(val a: Char, val b: Char, val weight: Int)

/** Vertices in the order Dijkstra finalises them, each with its distance and the vertex it was reached from. */
fun dijkstra(edges: List<Edge>, source: Char): Map<Char, Pair<Int, Char?>> {
    val tentative = mutableMapOf<Char, Pair<Int, Char?>>(source to (0 to null))
    val done = linkedMapOf<Char, Pair<Int, Char?>>()
    while (tentative.isNotEmpty()) {
        val (vertex, best) = tentative.minWith(compareBy({ it.value.first }, { it.key })).toPair()
        tentative -= vertex
        done[vertex] = best
        for (e in edges) {
            val other = if (e.a == vertex) e.b else if (e.b == vertex) e.a else continue
            val distance = best.first + e.weight
            if (other !in done && distance < (tentative[other]?.first ?: Int.MAX_VALUE)) tentative[other] = distance to vertex
        }
    }
    return done
}

package com.learn2win.core

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/** A built-in skill. Every seed gives a fresh problem whose answer is computed, never guessed. */
class BuiltInSkill(
    override val id: String,
    override val subject: String,
    override val title: String,
    override val idea: String,
    override val method: List<String>,
    private val make: (Random) -> Draft,
) : Skill {
    private val choice by lazy { problem(0).answer is Answer.Choice }
    override val ready get() = true
    override fun problem(seed: Long): Problem = make(Random(seed)).let {
        Problem(id, seed, it.prompt, it.data, it.tabular, it.answer, it.hints, it.solution)
    }
    override fun isChoice(seed: Long) = choice
    override fun nextSeed(used: List<Long>) = Random.nextLong(1, Long.MAX_VALUE)
}

class Draft(
    val prompt: String,
    val answer: Answer,
    val hints: List<String>,
    val solution: List<String>,
    val data: List<List<String>> = emptyList(),
    val tabular: Boolean = false,
)

private fun number(value: Double, unit: String, vararg known: Pair<Double, Mistake>) =
    Answer.Number(value, unit, known.filter { !matches(it.first, value) })

private fun missed(label: String, feedback: String) = Mistake(label, MistakeKind.MISSED_STEP, feedback)
private fun method(label: String, feedback: String) = Mistake(label, MistakeKind.WRONG_METHOD, feedback)
private fun misread(label: String, feedback: String) = Mistake(label, MistakeKind.MISREAD, feedback)

private fun Set<Char>.text() = sorted().joinToString("")
private fun <T> Random.sample(from: List<T>, n: Int) = from.shuffled(this).take(n)
private fun <T : Any> Random.until(attempt: () -> T?): T {
    repeat(20_000) { attempt()?.let { return it } }
    error("No problem found")
}
private fun log2(n: Int) = 31 - n.countLeadingZeroBits()

object Skills {
    const val COA = "Computer Architecture"
    const val DBMS = "DBMS"
    const val OS = "Operating Systems"
    const val DSA = "Data Structures & Algorithms"
    const val ML = "Machine Learning"

    private val amat = BuiltInSkill(
        "amat", COA, "Average memory access time",
        "Every access pays the hit time, because the cache is always checked first. Only the misses pay the extra trip to memory.",
        listOf("Write down hit time, miss rate and miss penalty.", "Turn the miss rate into a decimal.", "AMAT = hit time + miss rate × miss penalty."),
    ) { r ->
        val hit = r.nextInt(1, 5); val rate = r.nextInt(2, 13); val penalty = r.nextInt(4, 21) * 10
        val extra = rate * penalty / 100.0
        Draft(
            "A cache has a hit time of $hit ns and a miss rate of $rate%. A miss costs an extra $penalty ns. What is the average memory access time?",
            number(hit + extra, "ns",
                extra to missed("Left out the hit time", "You found the average cost of misses. Every access also pays the hit time."),
                (hit * (100 - rate) / 100.0 + extra) to method("Charged the hit time only on hits", "Misses check the cache too, so the hit time isn't scaled by the hit rate."),
                (hit + rate * penalty.toDouble()) to missed("Used the percentage as a whole number", "$rate% means ${fmt(rate / 100.0)}, not $rate."),
                (hit + penalty).toDouble() to missed("Ignored the miss rate", "Only some accesses miss, so weight the penalty by the miss rate.")),
            listOf("Which part of the cost does every access pay, and which part only some accesses?",
                "AMAT = hit time + miss rate × miss penalty.",
                "The miss part is ${fmt(rate / 100.0)} × $penalty ns. Work that out, then add what every access pays."),
            listOf("Miss rate as a decimal: ${fmt(rate / 100.0)}", "Average miss cost: ${fmt(rate / 100.0)} × $penalty = ${fmt(extra)} ns", "AMAT = $hit + ${fmt(extra)} = ${fmt(hit + extra)} ns"),
        )
    }

    private val amatTwoLevel = BuiltInSkill(
        "amat-two-level", COA, "AMAT with two cache levels",
        "The L1 miss penalty is itself an average access time: the time to get the data from L2, including L2's own misses.",
        listOf("Find the L1 miss penalty = L2 hit time + L2 local miss rate × memory time.", "AMAT = L1 hit time + L1 miss rate × that penalty."),
    ) { r ->
        val h1 = r.nextInt(2, 5); val m1 = r.nextInt(1, 5) * 5; val h2 = r.nextInt(4, 13) * 2
        val m2 = r.nextInt(2, 9) * 5; val mem = r.nextInt(5, 21) * 20
        val a = m1 / 100.0; val b = m2 / 100.0; val penalty = h2 + b * mem
        Draft(
            "L1 has a hit time of $h1 cycles and a miss rate of $m1%. L2 has a hit time of $h2 cycles and a local miss rate of $m2%. Going to memory costs another $mem cycles. What is the AMAT?",
            number(h1 + a * penalty, "cycles",
                (h1 + a * b * mem) to missed("Left out the L2 hit time", "Every L1 miss checks L2, so it pays the L2 hit time as well."),
                (h1 + a * h2 + b * mem) to method("Treated the local miss rate as global", "L2's local miss rate applies only to accesses that already missed in L1."),
                (h1 + penalty) to missed("Ignored the L1 miss rate", "Only L1 misses go to L2, so weight the penalty by the L1 miss rate."),
                (a * penalty) to missed("Left out the hit time", "Every access pays the L1 hit time.")),
            listOf("Work from the inside out. What does one L1 miss cost on average?",
                "L1 miss penalty = L2 hit time + L2 local miss rate × memory time.",
                "One L1 miss costs $h2 + ${fmt(b)} × $mem cycles. Use that as the penalty in the usual AMAT formula."),
            listOf("L1 miss penalty: $h2 + ${fmt(b)} × $mem = ${fmt(penalty)} cycles", "AMAT = $h1 + ${fmt(a)} × ${fmt(penalty)}", "AMAT = ${fmt(h1 + a * penalty)} cycles"),
        )
    }

    private val cacheBits = BuiltInSkill(
        "cache-address-bits", COA, "Tag, index and offset bits",
        "An address is split into three parts: the offset picks a byte in the block, the index picks a set, and the tag is whatever is left.",
        listOf("Offset bits = log₂(block size).", "Sets = cache size ÷ (block size × ways).", "Index bits = log₂(sets).", "Tag bits = address bits − index − offset."),
    ) { r ->
        val kb = 1 shl r.nextInt(3, 8); val block = 1 shl r.nextInt(4, 8); val ways = 1 shl r.nextInt(1, 4)
        val blocks = kb * 1024 / block; val sets = blocks / ways
        val offset = log2(block); val index = log2(sets); val tag = 32 - index - offset
        Draft(
            "A $ways-way set-associative cache holds $kb KB of data and uses $block-byte blocks and 32-bit byte addresses. How many tag bits does each block need?",
            number(tag.toDouble(), "bits",
                (32 - log2(blocks) - offset).toDouble() to missed("Ignored associativity", "You indexed by block. In a $ways-way cache each set holds $ways blocks, so there are fewer sets."),
                (32 - index).toDouble() to missed("Forgot the offset bits", "The byte offset inside the block isn't part of the tag."),
                index.toDouble() to misread("Gave the index bits", "That is the index. The question asks for the tag."),
                (32 - offset).toDouble() to missed("Forgot the index bits", "The bits that select the set aren't stored in the tag.")),
            listOf("The three fields add up to 32 bits. Which two can you find first?",
                "Number of sets = cache size ÷ (block size × ways).",
                "There are $sets sets and $block bytes in a block. Turn each into a number of bits and take both from 32."),
            listOf("Offset: log₂($block) = $offset bits", "Sets: ${kb * 1024} ÷ ($block × $ways) = $sets", "Index: log₂($sets) = $index bits", "Tag: 32 − $index − $offset = $tag bits"),
        )
    }

    private fun Random.fds(attributes: List<Char>, count: Int): List<Fd> = List(count) {
        val left = sample(attributes, nextInt(1, 3)).toSet()
        Fd(left, setOf((attributes - left).random(this)))
    }.distinct()

    private fun List<Fd>.rows() = map { listOf(it.toString()) }

    private val attributeClosure = BuiltInSkill(
        "attribute-closure", DBMS, "Attribute closure",
        "The closure of a set is everything you can work out from it. Start with the set itself, and keep adding right-hand sides whose whole left side you already have.",
        listOf("Start with the given attributes.", "Scan the dependencies. If a left side is fully inside your set, add its right side.", "Repeat until a full scan adds nothing."),
    ) { r ->
        val attrs = ('A'..'F').toList()
        val (start, fds) = r.until {
            val fds = r.fds(attrs, 5)
            val start = r.sample(attrs, r.nextInt(1, 3)).toSet()
            val once = fds.filter { start.containsAll(it.left) }.fold(start) { s, f -> s + f.right }
            val full = closure(start, fds)
            if (fds.size == 5 && full.size in start.size + 2..5 && once != full) start to fds else null
        }
        val steps = mutableListOf<String>(); var have = start
        while (true) {
            val fd = fds.firstOrNull { have.containsAll(it.left) && !have.containsAll(it.right) } ?: break
            have = have + fd.right
            steps += "$fd applies, giving ${have.text()}"
        }
        Draft(
            "R(A, B, C, D, E, F) has the dependencies below. Find the closure of {${start.sorted().joinToString(", ")}}.",
            Answer.Letters(have, start),
            listOf("What can you write down before using any dependency at all?",
                "Look for a dependency whose whole left side is in your set. Two-letter left sides need both letters.",
                "The first useful step: ${steps.first()}. Scan the list again from the top."),
            listOf("Start with ${start.text()}") + steps + "Nothing else can be added, so the closure is ${have.text()}",
            fds.rows(),
        )
    }

    private val candidateKey = BuiltInSkill(
        "candidate-keys", DBMS, "Candidate keys",
        "A candidate key determines every attribute, and stops doing so if you remove any attribute from it. The first half makes it a superkey; the second makes it minimal.",
        listOf("Attributes that never appear on a right side must be in every key.", "Compute the closure of your set. It must be the whole relation.", "Remove each attribute in turn to check that none is spare."),
    ) { r ->
        val relation = ('A'..'E').toSet()
        lateinit var fds: List<Fd>
        val (key, superkey, others) = r.until {
            fds = r.fds(relation.toList(), 4)
            val keys = candidateKeys(relation, fds)
            val key = keys.filter { it.size == 2 }.randomOrNull(r)
            val spare = key?.let { k -> (relation - k).map { k + it }.filter { it !in keys }.randomOrNull(r) }
            val others = subsets(relation).filter { it.size in 1..3 && closure(it, fds).size in 2..4 }
            if (fds.size == 4 && spare != null && others.size >= 2) Triple(key, spare, r.sample(others, 2)) else null
        }
        val options = (listOf(
            key.text() to null,
            superkey.text() to missed("Forgot to check it is minimal", "${superkey.text()} does determine everything, but you can drop an attribute and it still does. That makes it only a superkey."),
        ) + others.map {
            it.text() to missed("Didn't check the whole closure", "The closure of ${it.text()} is ${closure(it, fds).text()}, which isn't the whole relation.")
        }).shuffled(r)
        Draft(
            "R(A, B, C, D, E) has the dependencies below. Which of these is a candidate key?",
            Answer.Choice(options),
            listOf("A candidate key has to pass two tests. What are they?",
                "Compute the closure of each option. Cross out any that doesn't reach ABCDE.",
                "Two options reach ABCDE. One contains the other, so check which is minimal."),
            listOf("Closure of ${key.text()} is ABCDE, so it is a superkey") +
                key.sorted().map { a -> (key - a).let { "Without $a: closure of ${it.text()} is ${closure(it, fds).text()}, not enough" } } +
                "${key.text()} is minimal, so it is a candidate key",
            fds.rows(),
        )
    }

    private val normalForm = BuiltInSkill(
        "normal-forms", DBMS, "Highest normal form",
        "Each normal form bans one more kind of bad dependency. 2NF bans part of a key deciding a non-key attribute. 3NF bans non-keys deciding non-key attributes. BCNF bans any determinant that isn't a superkey.",
        listOf("Find all candidate keys, and mark the attributes that appear in any of them as prime.", "2NF: no part of a key determines a non-prime attribute.", "3NF: for each X → A, X is a superkey or A is prime.", "BCNF: for each X → A, X is a superkey."),
    ) { r ->
        val relation = ('A'..'D').toSet()
        val target = NormalForm.entries.random(r)
        val fds = r.until { r.fds(relation.toList(), r.nextInt(2, 4)).takeIf { it.size >= 2 && highestNormalForm(relation, it) == target } }
        val keys = candidateKeys(relation, fds); val prime = keys.flatten().toSet()
        val keyText = keys.joinToString(", ") { it.text() }
        val bad = fds.filter { closure(it.left, fds) != relation }
        val why = when (target) {
            NormalForm.FIRST -> {
                val part = keys.firstNotNullOf { k -> subsets(k).firstOrNull { p -> p != k && (closure(p, fds) - p).any { it !in prime } } }
                "${part.text()} is only part of a key, yet it determines ${(closure(part, fds) - part - prime).text()}, so 2NF fails"
            }
            NormalForm.SECOND -> "No partial dependencies, but in ${bad.first { (it.right - prime).isNotEmpty() }} the left side isn't a superkey and the right side isn't prime, so 3NF fails"
            NormalForm.THIRD -> "Every dependency has a superkey on the left or a prime attribute on the right, but the left side of ${bad.first()} isn't a superkey, so BCNF fails"
            NormalForm.BCNF -> "The left side of every dependency is a superkey, so BCNF holds"
        }
        Draft(
            "R(A, B, C, D) is in 1NF and has only the dependencies below. What is the highest normal form it satisfies?",
            Answer.Choice(NormalForm.entries.map { nf ->
                nf.title to when {
                    nf == target -> null
                    nf > target -> missed("Missed a violating dependency", "One of the dependencies breaks ${nf.title}. Test each one against its definition.")
                    else -> method("Rejected a normal form that holds", "It goes higher than ${nf.title}. Check whether the dependency that worried you really breaks the next one.")
                }
            }),
            listOf("You can't judge any normal form until you know the candidate keys.",
                "The candidate keys are: $keyText. Which attributes are prime?",
                "The prime attributes are ${prime.text()}. Test each dependency: is the left side a superkey, and if not, is the right side prime?"),
            listOf("Candidate keys: $keyText", "Prime attributes: ${prime.text()}", why, "Highest normal form: ${target.title}"),
            fds.rows(),
        )
    }

    private val scheduling = BuiltInSkill(
        "cpu-scheduling", OS, "CPU scheduling waiting time",
        "Waiting time is the time a process spends ready but not running. Once you have the Gantt chart, everything else is subtraction.",
        listOf("Draw the Gantt chart.", "Turnaround = completion − arrival.", "Waiting = turnaround − burst.", "Average over all processes."),
    ) { r ->
        val algorithm = r.nextInt(3)
        val quantum = r.nextInt(2, 4)
        val (jobs, done) = r.until {
            val bursts = r.sample((2..9).toList(), 4)
            val arrivals = if (algorithm == 2) List(4) { 0 } else listOf(0) + r.sample((1..5).toList(), 3).sorted()
            val jobs = List(4) { Job("P${it + 1}", arrivals[it], bursts[it]) }
            val done = when (algorithm) { 0 -> fcfs(jobs); 1 -> sjf(jobs); else -> roundRobin(jobs, quantum) }
            if (algorithm == 1 && done == fcfs(jobs)) null else jobs to done
        }
        val name = listOf("first come, first served", "non-preemptive shortest job first", "round robin with a time quantum of $quantum")[algorithm]
        val waits = jobs.indices.map { done[it] - jobs[it].arrival - jobs[it].burst }
        val turnaround = jobs.indices.sumOf { done[it] - jobs[it].arrival } / 4.0
        val noArrival = jobs.indices.sumOf { done[it] - jobs[it].burst } / 4.0
        val asFcfs = fcfs(jobs).let { c -> jobs.indices.sumOf { c[it] - jobs[it].arrival - jobs[it].burst } / 4.0 }
        val first = done.indices.minBy { done[it] }
        Draft(
            "These processes run under $name. What is the average waiting time?" + if (algorithm == 2) " The ready queue starts in the order P1 to P4." else "",
            number(waits.sum() / 4.0, "ms",
                turnaround to misread("Gave turnaround time", "That is the average turnaround. Take away each burst time to get waiting time."),
                noArrival to missed("Forgot to subtract arrival times", "A process isn't waiting before it arrives. Subtract its arrival time."),
                asFcfs to method("Ran the jobs in arrival order", "That is the answer for first come, first served. The question uses $name."),
                waits.sum().toDouble() to missed("Gave the total, not the average", "That is the total waiting time. Divide by the number of processes.")),
            listOf("Draw the Gantt chart first. Who runs at time 0, and when is the next decision made?",
                "Waiting = completion − arrival − burst, for each process.",
                "${jobs[first].name} finishes first, at time ${done[first]}. Continue the chart from there."),
            listOf("Completion times: " + jobs.indices.joinToString(", ") { "${jobs[it].name} = ${done[it]}" }) +
                jobs.indices.map { "${jobs[it].name} waits ${done[it]} − ${jobs[it].arrival} − ${jobs[it].burst} = ${waits[it]}" } +
                "Average: ${waits.sum()} ÷ 4 = ${fmt(waits.sum() / 4.0)} ms",
            listOf(listOf("Process", "Arrival", "Burst")) + jobs.map { listOf(it.name, "${it.arrival}", "${it.burst}") }, true,
        )
    }

    private val tlb = BuiltInSkill(
        "tlb-access-time", OS, "Effective access time with a TLB",
        "With a TLB hit you go to memory once, for the data. With a miss you go twice: once for the page table, once for the data. The TLB is checked either way.",
        listOf("Hit time = TLB + memory.", "Miss time = TLB + 2 × memory.", "Weight each by how often it happens, and add."),
    ) { r ->
        val t = r.nextInt(1, 5) * 5; val m = r.nextInt(5, 16) * 10; val hit = r.nextInt(14, 20) * 5; val h = hit / 100.0
        val value = t + m + (1 - h) * m
        Draft(
            "A TLB lookup takes $t ns, a memory access takes $m ns, and the TLB hit ratio is $hit%. The page table is single-level and kept in memory. What is the effective access time?",
            number(value, "ns",
                (h * (t + m) + (1 - h) * (t + m)) to missed("Forgot the page table access", "On a miss you first read the page table from memory, then the data. That is two memory accesses."),
                (h * (t + m) + (1 - h) * 2 * m) to missed("Forgot the TLB lookup on a miss", "The TLB is searched before you know it is a miss, so its time counts there too."),
                (h * t + (1 - h) * (t + m)) to missed("Forgot to fetch the data", "The TLB gives only the frame number. You still have to read the data from memory."),
                (h * (t + 2 * m) + (1 - h) * (t + m)) to method("Swapped hits and misses", "You weighted the slow path by the hit ratio. Hits are the fast path.")),
            listOf("How many times do you go to memory on a TLB hit? And on a miss?",
                "Hit: TLB + memory. Miss: TLB + 2 × memory.",
                "A hit takes ${t + m} ns and a miss takes ${t + 2 * m} ns. Weight them by $hit% and ${100 - hit}%."),
            listOf("Hit: $t + $m = ${t + m} ns", "Miss: $t + 2 × $m = ${t + 2 * m} ns", "EAT = ${fmt(h)} × ${t + m} + ${fmt(1 - h)} × ${t + 2 * m} = ${fmt(value)} ns"),
        )
    }

    private val pageReplacement = BuiltInSkill(
        "page-replacement", OS, "Page replacement faults",
        "FIFO evicts the page that was loaded longest ago. LRU evicts the page that was used longest ago. The difference shows up when an old page is used again.",
        listOf("Draw one column for each reference.", "If the page is in a frame, it is a hit.", "If not, count a fault and evict by the rule.", "Count the first loads too."),
    ) { r ->
        val lru = r.nextBoolean()
        val refs = r.until {
            val refs = mutableListOf<Int>()
            while (refs.size < 12) r.nextInt(0, 6).let { if (refs.lastOrNull() != it) refs += it }
            refs.takeIf { fifoFaults(it, 3) != lruFaults(it, 3) }
        }
        val faults = if (lru) lruFaults(refs, 3) else fifoFaults(refs, 3)
        val other = if (lru) fifoFaults(refs, 3) else lruFaults(refs, 3)
        val name = if (lru) "LRU" else "FIFO"
        val memory = ArrayDeque<Int>()
        val trace = refs.map { p ->
            val present = p in memory
            var note = "hit"
            if (present) { if (lru) { memory.remove(p); memory.addLast(p) } }
            else { note = if (memory.size == 3) "fault, evicts ${memory.removeFirst()}" else "fault"; memory.addLast(p) }
            "Page $p: $note"
        }
        val firstEviction = trace.indexOfFirst { "evicts" in it }
        Draft(
            "Pages are referenced in the order below, with 3 frames that start empty. How many page faults does $name cause?",
            number(faults.toDouble(), "faults",
                other.toDouble() to method("Used the other replacement rule", "That is the count for ${if (lru) "FIFO, which looks at load time. LRU looks at the last use" else "LRU, which looks at the last use. FIFO looks only at load time"}."),
                (12 - faults).toDouble() to misread("Counted hits", "That is the number of hits. The question asks for faults."),
                (faults - 3).toDouble() to missed("Left out the first three loads", "Filling empty frames counts as a fault too.")),
            listOf("What does $name look at when it picks a page to evict?",
                if (lru) "On a hit, that page becomes the most recently used. Update the order each time." else "A hit changes nothing in FIFO. Only the load order matters.",
                "The first eviction happens at reference ${firstEviction + 1}: ${trace[firstEviction].replaceFirstChar(Char::lowercase)}. Carry on from there."),
            trace + "Total: $faults faults",
            listOf(refs.map(Int::toString)),
        )
    }

    private val avl = BuiltInSkill(
        "avl-rotations", DSA, "AVL rotations after insertion",
        "After an insertion, find the lowest node that has become unbalanced. The first two steps from it towards the new key name the case.",
        listOf("Insert as in a normal search tree.", "Walk up from the new key to the first node with balance +2 or −2.", "Read the two steps down from there: LL, RR, LR or RL.", "Straight paths need one rotation, bent paths need two."),
    ) { r ->
        val target = Rotation.entries.random(r)
        val (keys, node) = r.until {
            var root: AvlNode? = null
            val keys = mutableListOf<Int>()
            var found: Pair<Int, Rotation>? = null
            for (k in r.sample((1..60).toList(), 8)) {
                root = bstInsert(root, k); keys += k
                found = imbalanceAfter(root, k)
                if (found != null) break
            }
            found?.takeIf { it.second == target && keys.size >= 4 }?.let { keys to it.first }
        }
        val last = keys.last()
        val steps = target.name.map { if (it == 'L') "left" else "right" }
        Draft(
            "These keys are inserted into an empty AVL tree in this order. Inserting the last key, $last, unbalances the tree. Which rotation fixes it?",
            Answer.Choice(Rotation.entries.map { option ->
                option.title to when {
                    option == target -> null
                    option.name.toSet().size == target.name.toSet().size -> method("Mirrored the rotation case", "Right shape, wrong side. Read the two steps from the unbalanced node down to the new key.")
                    target.name.toSet().size == 2 -> method("Missed that the path bends", "The path from the unbalanced node to the new key changes direction, so one rotation won't fix it.")
                    else -> method("Used two rotations on a straight path", "Both steps go the same way, so a single rotation is enough.")
                }
            }),
            listOf("Draw the tree, insert $last, and write the balance factor on each node above it.",
                "Start at $last and walk up. Stop at the first node whose balance is +2 or −2.",
                "The unbalanced node is $node. Take two steps from it towards $last. Which way does each go?"),
            listOf("The lowest unbalanced node is $node", "From $node towards $last: ${steps[0]}, then ${steps[1]}", target.title),
            listOf(keys.map(Int::toString)),
        )
    }

    private val knapsackSkill = BuiltInSkill(
        "knapsack", DSA, "0/1 knapsack",
        "Each item is taken whole or not at all, so the best ratio first can waste space. Dynamic programming compares taking and leaving each item at every capacity.",
        listOf("Let V(i, c) be the best value using the first i items with capacity c.", "V(i, c) = max(V(i−1, c), value + V(i−1, c − weight)).", "Skip the second choice when the item doesn't fit.", "The answer is V(n, capacity)."),
    ) { r ->
        val capacity = r.nextInt(8, 14)
        val items = r.until {
            List(4) { Item("Item ${it + 1}", r.nextInt(2, 9), r.nextInt(5, 31)) }
                .takeIf { greedyByRatio(it, capacity) != knapsack(it, capacity) && it.sumOf(Item::weight) > capacity }
        }
        val best = bestItems(items, capacity); val value = best.sumOf { it.value }
        val unbounded = IntArray(capacity + 1).also { v -> for (c in 1..capacity) for (i in items) if (i.weight <= c) v[c] = maxOf(v[c], v[c - i.weight] + i.value) }[capacity]
        val firstTwo = knapsack(items.take(2), capacity)
        Draft(
            "Pick from these items for a knapsack of capacity $capacity. Each item can be used at most once, whole. What is the greatest total value?",
            number(value.toDouble(), "",
                greedyByRatio(items, capacity).toDouble() to method("Used greedy instead of DP", "Taking the best value-to-weight ratio first leaves wasted space here. Compare whole combinations."),
                fractionalKnapsack(items, capacity) to misread("Split an item", "That is the fractional knapsack. Here items can't be split."),
                unbounded.toDouble() to misread("Reused an item", "You used an item more than once. In 0/1 knapsack each is available once.")),
            listOf("Is taking the best ratio first guaranteed to work when items can't be split?",
                "For each item and capacity, compare leaving it with taking it and filling the space that remains.",
                "With only items 1 and 2 the best value is $firstTwo. Now bring in items 3 and 4."),
            listOf("Best choice: " + best.joinToString(" + ") { it.name }, "Weight: ${best.joinToString(" + ") { "${it.weight}" }} = ${best.sumOf { it.weight }}, within $capacity",
                "Value: ${best.joinToString(" + ") { "${it.value}" }} = $value", "Every other combination that fits is worth no more"),
            listOf(listOf("Item", "Weight", "Value")) + items.map { listOf(it.name, "${it.weight}", "${it.value}") }, true,
        )
    }

    private val shortestPath = BuiltInSkill(
        "dijkstra", DSA, "Dijkstra's shortest path",
        "Dijkstra always finalises the closest unfinished vertex. A longer-looking route can win, because distances are updated whenever a cheaper way in is found.",
        listOf("Set the source to 0 and everything else to infinity.", "Finalise the unvisited vertex with the smallest distance.", "Update its neighbours if going through it is cheaper.", "Repeat until the target is finalised."),
    ) { r ->
        val vertices = "ABCDE".toList()
        val edges = r.until {
            val pairs = vertices.flatMapIndexed { i, a -> vertices.drop(i + 1).map { a to it } }
            val edges = pairs.filter { it == 'A' to 'E' || r.nextInt(100) < 65 }.map { (a, b) -> Edge(a, b, if (a == 'A' && b == 'E') r.nextInt(11, 18) else r.nextInt(1, 10)) }
            val d = dijkstra(edges, 'A')
            val hops = generateSequence('E') { d[it]?.second }.count() - 1
            edges.takeIf { d.size == 5 && hops >= 2 && it.size in 6..8 }
        }
        val result = dijkstra(edges, 'A'); val distance = result.getValue('E').first
        val path = generateSequence('E') { result.getValue(it).second }.toList().reversed()
        // Walk to the nearest unvisited neighbour each time, the usual wrong shortcut.
        var at = 'A'; var walked = 0; val seen = mutableSetOf('A')
        while (at != 'E') {
            val step = edges.filter { (it.a == at && it.b !in seen) || (it.b == at && it.a !in seen) }.minByOrNull { it.weight } ?: break
            at = if (step.a == at) step.b else step.a
            seen += at; walked += step.weight
        }
        val direct = edges.first { it.a == 'A' && it.b == 'E' }.weight
        val second = result.entries.elementAt(1)
        val known = buildList {
            add(direct.toDouble() to method("Took the direct edge", "The direct edge isn't the cheapest way. Check the routes through other vertices."))
            if (at == 'E') add(walked.toDouble() to method("Followed the nearest neighbour", "You went to the closest vertex from where you stood. Dijkstra compares total distances from the source."))
            add((path.size - 1).toDouble() to misread("Counted edges", "That is the number of edges on the path. The question asks for the total weight."))
        }
        Draft(
            "The edges of an undirected graph are listed below with their weights. What is the shortest distance from A to E?",
            number(distance.toDouble(), "", *known.toTypedArray()),
            listOf("Keep a table of the best known distance from A to each vertex. What goes in it at the start?",
                "Finalise the smallest unfinalised distance, then update its neighbours through it.",
                "The first vertex finalised after A is ${second.key}, at distance ${second.value.first}. Update its neighbours next."),
            result.entries.takeWhile { it.key != 'E' }.map { "Finalise ${it.key} at distance ${it.value.first}" } + listOf("Finalise E at distance $distance", "Path: ${path.joinToString(" – ")}"),
            listOf(listOf("Edge", "Weight")) + edges.map { listOf("${it.a} – ${it.b}", "${it.weight}") }, true,
        )
    }

    private val svm = BuiltInSkill(
        "svm-margin", ML, "SVM margin and distance",
        "The weight vector w points across the boundary, and its length sets the scale. A longer w means a narrower margin. Any distance to the boundary is divided by the length of w.",
        listOf("Find ‖w‖ = √(w₁² + w₂²).", "Margin width = 2 ÷ ‖w‖.", "Distance from a point = |w·x + b| ÷ ‖w‖."),
    ) { r ->
        val (w1, w2) = listOf(3 to 4, 4 to 3, 6 to 8, 8 to 6, 5 to 12, 12 to 5).random(r)
        val norm = sqrt((w1 * w1 + w2 * w2).toDouble())
        if (r.nextInt(3) == 0) {
            val b = r.nextInt(1, 10)
            Draft(
                "A hard-margin linear SVM has w = ($w1, $w2) and b = −$b. How wide is the margin between the two supporting hyperplanes? Round to 2 decimal places.",
                number(2 / norm, "",
                    1 / norm to missed("Gave half the margin", "That is the distance from the boundary to one side. The full width covers both sides."),
                    2 / (norm * norm) to missed("Forgot the square root", "You divided by ‖w‖². The margin uses ‖w‖."),
                    2.0 / (w1 + w2) to method("Added the components of w", "The length of w is √(w₁² + w₂²), not w₁ + w₂."),
                    norm to missed("Gave the length of w", "That is ‖w‖. The margin is 2 divided by it.")),
                listOf("Does the margin depend on b?", "Margin width = 2 ÷ ‖w‖.", "‖w‖ = √($w1² + $w2²) = √${w1 * w1 + w2 * w2}."),
                listOf("‖w‖ = √(${w1 * w1} + ${w2 * w2}) = ${fmt(norm)}", "b moves the boundary but doesn't change the width", "Margin = 2 ÷ ${fmt(norm)} = ${fmt(2 / norm)}"),
            )
        } else {
            val (x1, x2, b) = r.until { Triple(r.nextInt(-4, 7), r.nextInt(-4, 7), r.nextInt(1, 13)).takeIf { (x, y, c) -> abs(w1 * x + w2 * y - c) > 3 } }
            val score = w1 * x1 + w2 * x2 - b
            fun p(n: Int) = if (n < 0) "(−${-n})" else "$n"
            Draft(
                "A linear SVM has w = ($w1, $w2) and b = −$b, with the boundary w·x + b = 0. How far is the point (${"$x1".replace('-', '−')}, ${"$x2".replace('-', '−')}) from the boundary? Round to 2 decimal places.",
                number(abs(score) / norm, "",
                    abs(score).toDouble() to missed("Didn't divide by the length of w", "That is |w·x + b|. Divide by ‖w‖ to turn it into a distance."),
                    abs(score + b) / norm to missed("Left out b", "The boundary is shifted by b, so include it."),
                    abs(score + 2 * b) / norm to misread("Used the wrong sign for b", "b is negative here, so it is subtracted."),
                    abs(score) / (norm * norm) to missed("Forgot the square root", "You divided by ‖w‖². Distance uses ‖w‖."),
                    score / norm to misread("Gave a negative distance", "The sign tells you which side the point is on. Distance is the absolute value.")),
                listOf("First put the point into w·x + b. What does the size of that number tell you?",
                    "Distance = |w·x + b| ÷ ‖w‖.", "w·x + b = $w1 × ${p(x1)} + $w2 × ${p(x2)} − $b. You still need ‖w‖."),
                listOf("w·x + b = $w1 × ${p(x1)} + $w2 × ${p(x2)} − $b = ${"$score".replace('-', '−')}", "‖w‖ = √(${w1 * w1} + ${w2 * w2}) = ${fmt(norm)}", "Distance = ${abs(score)} ÷ ${fmt(norm)} = ${fmt(abs(score) / norm)}"),
            )
        }
    }

    private val bayes = BuiltInSkill(
        "bayes-posterior", ML, "Bayes' theorem",
        "A positive result can come from a true case or a false alarm. The posterior is the true cases' share of all the positives, so a rare condition can stay unlikely even after a positive test.",
        listOf("True positives = prior × sensitivity.", "False positives = (1 − prior) × false positive rate.", "Posterior = true positives ÷ (true + false positives)."),
    ) { r ->
        val prior = r.nextInt(1, 5) * 5; val sens = r.nextInt(14, 20) * 5; val fpr = r.nextInt(1, 6) * 5
        val tp = prior * sens / 100.0; val fp = (100 - prior) * fpr / 100.0; val post = 100 * tp / (tp + fp)
        Draft(
            "$prior% of emails are spam. A filter flags $sens% of spam, and wrongly flags $fpr% of normal email. An email is flagged. What is the probability that it is spam? Answer as a percentage, to 2 decimal places.",
            number(post, "%",
                sens.toDouble() to method("Confused P(flagged | spam) with P(spam | flagged)", "$sens% is how often spam gets flagged. The question asks how often flagged email is spam."),
                tp to missed("Didn't divide by all flagged email", "That is the share of all email that is spam and flagged. Divide by everything that gets flagged."),
                100.0 * sens / (sens + fpr) to missed("Ignored the prior", "Spam and normal email aren't equally common. Weight each rate by how common that type is."),
                post / 100 to misread("Gave a fraction, not a percentage", "Right idea, but the question asks for a percentage. Multiply by 100."),
                100 * tp / fp to missed("Divided by false alarms only", "The total flagged includes the spam that was flagged too.")),
            listOf("Imagine 1,000 emails. How many are spam, and how many are not?",
                "P(spam | flagged) = flagged spam ÷ all flagged email.",
                "Out of 1,000 emails, ${fmt(tp * 10)} are spam and flagged. Now find how many normal emails are flagged."),
            listOf("Out of 1,000 emails, ${prior * 10} are spam and ${1000 - prior * 10} are not", "Flagged spam: ${fmt(tp * 10)}", "Flagged normal email: ${fmt(fp * 10)}",
                "Posterior = ${fmt(tp * 10)} ÷ ${fmt((tp + fp) * 10)} = ${fmt(post)}%"),
        )
    }

    private val kMeans = BuiltInSkill(
        "k-means-step", ML, "One step of k-means",
        "Each round does two things: every point joins its nearest centroid, then each centroid moves to the mean of the points that joined it.",
        listOf("Find each point's distance to both centroids.", "Assign it to the nearer one.", "New centroid = mean of its assigned points only."),
    ) { r ->
        val (points, c1, c2) = r.until {
            val points = r.sample((1..30).toList(), 6).sorted()
            val c1 = r.nextInt(2, 14); val c2 = r.nextInt(16, 29)
            val near = points.count { abs(it - c1) < abs(it - c2) }
            Triple(points, c1, c2).takeIf { near in 2..4 && points.none { abs(it - c1) == abs(it - c2) } }
        }
        val a = points.filter { abs(it - c1) < abs(it - c2) }; val b = points - a.toSet()
        Draft(
            "Run one step of k-means on the points below, with starting centroids $c1 and $c2. Where does the first centroid (now at $c1) move to? Round to 2 decimal places.",
            number(a.average(), "",
                (a.sum() + c1) / (a.size + 1.0) to method("Averaged in the old centroid", "The old centroid isn't a data point. Average only the points assigned to it."),
                b.average() to misread("Gave the other centroid", "That is where the centroid at $c2 moves."),
                points.average() to missed("Skipped the assignment step", "That is the mean of every point. First split the points by nearest centroid."),
                a.sum().toDouble() to missed("Gave the sum, not the mean", "Divide by the number of points in the cluster.")),
            listOf("Which has to happen first: moving the centroids, or assigning the points?",
                "Points closer to $c1 than to $c2 belong to the first cluster. The halfway mark is ${fmt((c1 + c2) / 2.0)}.",
                "The first cluster has ${a.size} points: every point below ${fmt((c1 + c2) / 2.0)}. Take their mean."),
            listOf("Closer to $c1: ${a.joinToString(", ")}", "Closer to $c2: ${b.joinToString(", ")}", "New centroid = (${a.joinToString(" + ")}) ÷ ${a.size} = ${fmt(a.average())}"),
            listOf(points.map(Int::toString)),
        )
    }

    val all: List<Skill> = listOf(
        amat, amatTwoLevel, cacheBits,
        attributeClosure, candidateKey, normalForm,
        scheduling, tlb, pageReplacement,
        avl, knapsackSkill, shortestPath,
        svm, bayes, kMeans,
    )
}

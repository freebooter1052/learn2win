package com.learn2win.core

import kotlinx.serialization.Serializable

/** One thing a student can be good or bad at, with problems to practise it on. */
interface Skill {
    val id: String
    val subject: String
    val title: String
    /** The idea in a few plain sentences, readable before or during guided practice. */
    val idea: String
    /** The method as it would be laid out in an exam. */
    val method: List<String>
    /** False when there is no problem to give yet. */
    val ready: Boolean
    fun problem(seed: Long): Problem
    fun isChoice(seed: Long): Boolean
    /** The next problem to give, avoiding the [used] ones (oldest first) while there are others. */
    fun nextSeed(used: List<Long>): Long
}

/** A skill made from the student's own material. Problems are written in batches and kept, with the seed as their index. */
@Serializable
data class StudyTopic(
    override val id: String,
    override val subject: String,
    override val title: String,
    override val idea: String,
    /** The same idea with the proper terminology. */
    val technical: String,
    /** How to write it as an exam answer. */
    val examAnswer: String,
    override val method: List<String>,
    /** Facts and notation taken from the material, so more problems can be written without sending it again. */
    val notes: String,
    /** The file or topic it came from, with the page when known. */
    val source: String,
    val problems: List<Problem> = emptyList(),
) : Skill {
    override val ready get() = problems.isNotEmpty()
    override fun problem(seed: Long) = problems[seed.toInt()]
    override fun isChoice(seed: Long) = problems.getOrNull(seed.toInt())?.answer is Answer.Choice
    override fun nextSeed(used: List<Long>): Long =
        problems.indices.map(Int::toLong).minBy { used.lastIndexOf(it) }

    fun unseen(log: List<Attempt>) = problems.size - log.filter { it.skillId == id }.map { it.seed }.distinct().size

    fun plus(added: List<Problem>) = copy(problems = problems + added.mapIndexed { i, p -> p.copy(skillId = id, seed = (problems.size + i).toLong()) })
}

/** Every skill the student can practise: the built-in ones and those made from their material. */
class Library(val topics: List<StudyTopic> = emptyList()) {
    val skills: List<Skill> = Skills.all + topics
    private val byId = skills.associateBy { it.id }
    operator fun get(id: String): Skill? = byId[id]

    fun start(skillId: String, mode: Mode, review: Boolean, log: List<Attempt>): Session {
        val used = log.filter { it.skillId == skillId }.map { it.seed }
        val seed = byId.getValue(skillId).nextSeed(used)
        return Session(byId.getValue(skillId).problem(seed), mode, review)
    }
}

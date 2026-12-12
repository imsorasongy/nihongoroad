package com.nihongoroad.core

/**
 * 대화에 나오는 사람의 얼굴 고르기.
 * 얼굴 그림 이름은 face_{성별 f|m}_{나이 y|m|s}_{번호 두 자리}. (y: 20대, m: 30~40대, s: 50~60대)
 * 역할 이름(부장·교수·학생…)과 레벨로 나이대를 정하고, 대화 id로 그 안에서 한 명을 고름.
 * 같은 대화의 두 사람은 늘 다른 얼굴.
 */
object Cast {
    /** 나이대별 얼굴 수. 그림을 더 넣으면 여기 숫자만 고치면 됨. */
    val counts: Map<String, Int> = mapOf(
        "f_y" to 8, "m_y" to 6,
        "f_m" to 10, "m_m" to 10,
        "f_s" to 6, "m_s" to 7,
    )

    private val senior = listOf("부장", "사장", "회장", "전무", "상무", "본부장", "위원장", "교수", "교장", "의사", "장인", "선생님", "원장", "이사", "할머니", "할아버지", "집주인")
    private val young = listOf("학생", "친구", "유학생", "신입", "아르바이트", "후배", "점원")

    fun age(d: Dialogue, s: Int, level: Level?): Char {
        val label = d.sp.getOrNull(s)?.ko.orEmpty()
        if (senior.any { it in label }) return 's'
        if (young.any { it in label }) return 'y'
        val learner = s == d.me
        return when (level) {
            Level.N5, Level.N4, null -> if (learner || label.length <= 4) 'y' else 'm'
            Level.N3 -> if (learner && d.id.hashCode() % 2 == 0) 'y' else 'm'
            else -> 'm'
        }
    }

    private fun bucket(d: Dialogue, s: Int, level: Level?): String {
        val g = if (d.sp.getOrNull(s)?.g == "m") 'm' else 'f'
        return "${g}_${age(d, s, level)}"
    }

    /** 학습자(내가 맡는 사람) 얼굴: 「의뢰인의 진실」 주인공 한서준(남)·윤서연(여). */
    const val HERO_M = "face_hero_m"
    const val HERO_F = "face_hero_f"

    /**
     * 얼굴 그림 이름(확장자 없음).
     * 학습자 역할은 나이 든 역할(부장·교수 등)이 아니면 한서준·윤서연이 맡음.
     */
    fun face(d: Dialogue, s: Int, level: Level?): String {
        if (s == d.me && age(d, s, level) != 's') return if (d.sp.getOrNull(s)?.g == "m") HERO_M else HERO_F
        val b = bucket(d, s, level)
        val n = counts.getValue(b)
        var i = Math.floorMod((d.id + "#" + s).hashCode(), n)
        if (s == 1 && bucket(d, 0, level) == b) {
            val other = Math.floorMod((d.id + "#0").hashCode(), n)
            if (other == i) i = (i + 1) % n
        }
        return "face_${b}_%02d".format(i + 1)
    }
}

package com.example.model

data class Piece(
    val id: String,
    val type: PieceType,
    val faction: Faction,
    val isPromoted: Boolean = false,
    val isCondemned: Boolean = false
) {
    val activeType: PieceType get() = if (type == PieceType.PIKEMAN && isPromoted) PieceType.VETERAN else type
    val notationChar: Char get() = if (faction == Faction.WHITE) activeType.code.uppercaseChar() else activeType.code.lowercaseChar()

    fun promote(): Piece = if (type == PieceType.PIKEMAN) copy(isPromoted = true) else this
    fun setCondemned(condemned: Boolean): Piece = copy(isCondemned = condemned)

    companion object {
        private var idCounter = 0

        fun create(type: PieceType, faction: Faction, isPromoted: Boolean = false): Piece {
            idCounter++
            val prefix = if (faction == Faction.WHITE) "W" else "B"
            return Piece(
                id = "${prefix}_${type.code}_$idCounter",
                type = type,
                faction = faction,
                isPromoted = isPromoted
            )
        }
    }
}

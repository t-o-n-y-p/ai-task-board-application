package com.taskboard.backend.board;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;

/** Join entity for the many-to-many relationship between cards and labels. */
@Entity
@Table(name = "card_labels")
@IdClass(CardLabel.CardLabelId.class)
public class CardLabel {

    @jakarta.persistence.Column(name = "card_id", nullable = false, updatable = false)
    @Id
    private UUID cardId;

    @jakarta.persistence.Column(name = "label_id", nullable = false, updatable = false)
    @Id
    private UUID labelId;

    protected CardLabel() {}

    public CardLabel(UUID cardId, UUID labelId) {
        this.cardId = cardId;
        this.labelId = labelId;
    }

    public UUID getCardId() {
        return cardId;
    }

    public UUID getLabelId() {
        return labelId;
    }

    public static class CardLabelId implements java.io.Serializable {

        private UUID cardId;
        private UUID labelId;

        protected CardLabelId() {}

        public UUID getCardId() {
            return cardId;
        }

        public void setCardId(UUID cardId) {
            this.cardId = cardId;
        }

        public UUID getLabelId() {
            return labelId;
        }

        public void setLabelId(UUID labelId) {
            this.labelId = labelId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof CardLabelId that)) return false;
            return Objects.equals(cardId, that.cardId) && Objects.equals(labelId, that.labelId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(cardId, labelId);
        }
    }
}

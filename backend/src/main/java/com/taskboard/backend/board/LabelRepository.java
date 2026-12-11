package com.taskboard.backend.board;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LabelRepository extends JpaRepository<Label, UUID> {

    Optional<Label> findByName(String name);

    List<Label> findByNameStartingWithIgnoreCaseOrderByNameAsc(String prefix);
}

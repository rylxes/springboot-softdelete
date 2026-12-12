package com.github.rylxes.softdelete.it;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StockNoteRepository extends JpaRepository<StockNote, Long> {
}

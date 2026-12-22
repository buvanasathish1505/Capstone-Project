package com.capstone.fraudcase.persistence;

import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.Repository;

import java.util.Optional;

/** Exposes insert and read operations only: no update or delete methods exist for append-only records. */
@NoRepositoryBean
public interface AppendOnlyRepository<T, ID> extends Repository<T, ID> {
    <S extends T> S save(S entity);

    Optional<T> findById(ID id);

    long count();
}

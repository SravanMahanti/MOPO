package com.mopo.repository;

import com.mopo.entity.DiscussionReply;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DiscussionReplyRepository extends JpaRepository<DiscussionReply, Long> {

    List<DiscussionReply> findByThreadIdOrderByCreatedAtAsc(Long threadId);

    long countByThreadId(Long threadId);
}

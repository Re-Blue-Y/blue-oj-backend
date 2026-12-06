package com.blue.blueojbackend.transactionlistener;

import com.blue.blueojbackend.domain.event.SubmitCreatedEvent;
import com.blue.blueojbackend.mq.JudgeMessagePublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "rocketmq", name = "enabled", havingValue = "true")
public class JudgeEventListener {

    private final JudgeMessagePublisher judgeMessagePublisher;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSubmitCreated(SubmitCreatedEvent event) {
        judgeMessagePublisher.publish(event.submitId());
    }
}

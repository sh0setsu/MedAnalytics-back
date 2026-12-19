package ru.medanalytics.logging;

import lombok.extern.log4j.Log4j2;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.*;
import org.springframework.stereotype.Component;
import ru.medanalytics.exception.ApiException;

@Aspect
@Component
@Log4j2
public class LoggingAspect {

    @Around("""
    execution(public * ru.medanalytics.controller..*(..))
    || execution(public * ru.medanalytics.service..*(..))
    || execution(public * ru.medanalytics.lab.LabController.*(..))
    || execution(public * ru.medanalytics.lab.LabService.*(..))
    || execution(public * ru.medanalytics.chat.ChatUserController.*(..))
    || bean(*Repository)
    """)
    public Object logLayer(ProceedingJoinPoint point) throws Throwable {
        String operation = point.getSignature().toShortString();
        long started = System.nanoTime();

        log.trace("Enter {}", operation);

        try {
            Object result = point.proceed();

            log.debug(
                    "Completed {} in {} ms",
                    operation,
                    (System.nanoTime() - started) / 1_000_000
            );

            return result;
        } catch (ApiException ex) {
            log.debug(
                    "Rejected {} status={}",
                    operation,
                    ex.getStatus().value()
            );
            throw ex;
        } catch (Throwable ex) {
            log.error(
                    "Failed {} exception={}",
                    operation,
                    ex.getClass().getSimpleName()
            );
            throw ex;
        }
    }
}
package com.dsg.nexusmod.di;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca uma classe de serviço/use-case que pode ser resolvida pelo
 * {@code ApplicationComposer}.
 *
 * <p>Classes anotadas com {@code @Service} são registradas/descobertas pelo
 * container de injeção leve da aplicação e podem receber dependências via
 * {@link Inject}. A anotação é retida em runtime e aplica-se apenas a tipos.</p>
 *
 * <p>Na arquitetura em camadas, serviços da camada de aplicação (use-cases) e
 * adaptadores internos costumam ser anotados com {@code @Service}; plugins não
 * dependem deste container, mas apenas dos contratos de
 * {@code com.dsg.nexusmod.osgi}.</p>
 *
 * @see Inject
 * @see Provides
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Service {
}

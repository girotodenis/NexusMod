package com.dsg.nexusmod.ui.lifecycle;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca o método chamado quando o controller é descartado definitivamente.
 *
 * <p>Invocado pelo despachante de ciclo de vida ao remover/fechar a
 * tela/painel ou no unload do plugin. Deve ser usado para liberar recursos,
 * cancelar assinaturas e encerrar sessões. O método pode receber ou não
 * parâmetros, conforme o despachante; a anotação não possui elementos e é
 * retida em runtime.</p>
 *
 * @see OnInit
 * @see OnChange
 * @see OnHide
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface OnDispose {
}

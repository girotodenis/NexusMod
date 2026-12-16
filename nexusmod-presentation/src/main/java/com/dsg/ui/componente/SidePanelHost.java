package com.dsg.ui.componente;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import javax.swing.JPanel;

import com.dsg.nexusmod.ui.SidePanelDefinition;
import com.dsg.nexusmod.ui.SidePanelMode;

/**
 * Modelo/estado dos painéis laterais (DOCKED/OVERLAY): registro, ordenação e
 * painel ativo.
 *
 * <p>Esta classe separa o estado lógico dos painéis laterais da renderização
 * Swing, que fica a cargo do {@code JPanelApp}. O {@code AppController}
 * registra definições de painéis contribuídas pelos plugins e o
 * {@link SidePanelHost} mantém os registros ({@link Entry}), o identificador do
 * painel ativo e a ordenação (por {@code order()} e depois por {@code id}).</p>
 *
 * <p>Não é thread-safe: deve ser manipulado na EDT, assim como as operações de
 * UI correlatas. O estado persistido (abertura, recolhimento e largura) é
 * gerenciado pelo {@code AppController} via {@code AppearanceSettings}, não
 * por esta classe.</p>
 *
 * @see Entry
 * @see SidePanelMode
 */
public class SidePanelHost {

	/**
	 * Registro de estado de um painel lateral.
	 */
	public static class Entry {
		/**
		 * Identificador único do painel lateral (vem de {@code SidePanelDefinition.id()}).
		 */
		public final String id;
		/**
		 * Identificador do plugin que registrou o painel, ou {@code null} para painéis
		 * internos do host.
		 */
		public final String pluginId;
		/**
		 * Definição declarativa (título, ícone, modo DOCKED/OVERLAY, larguras e ordem).
		 */
		public final SidePanelDefinition definition;
		/**
		 * Painel Swing com o conteúdo do painel lateral, criado sob demanda na primeira
		 * exibição e substituído por um painel vazio ao descartar o controller.
		 */
		public JPanel contentPanel;
		/**
		 * Largura atual do painel em pixels, ajustada pelo usuário ao arrastar a
		 * divisória ou alterada pelo host.
		 */
		public int width;
		/**
		 * Indica se o painel está recolhido na forma de faixa lateral.
		 */
		public boolean collapsed;
		/**
		 * Largura preferida inicial, derivada de {@code definition.preferredWidth()} ou
		 * da largura padrão quando a definição não informa valor positivo.
		 */
		public final int preferredWidth;

		/**
		 * Cria o registro de um painel lateral.
		 *
		 * <p>A largura é inicializada com {@code definition.preferredWidth()} quando
		 * positiva, senão com {@code defaultWidth}; o estado recolhido começa ativo
		 * apenas se o painel for recolhível e {@code definition.startCollapsed()} for
		 * verdadeiro.</p>
		 *
		 * @param id identificador único do painel
		 * @param pluginId plugin de origem (pode ser {@code null})
		 * @param definition definição declarativa do painel
		 * @param contentPanel painel de conteúdo inicial (normalmente vazio até a
		 *        primeira exibição)
		 * @param defaultWidth largura padrão usada quando a definição não define uma
		 *        largura preferida positiva
		 */
		public Entry(String id, String pluginId, SidePanelDefinition definition, JPanel contentPanel,
				int defaultWidth) {
			this.id = id;
			this.pluginId = pluginId;
			this.definition = definition;
			this.contentPanel = contentPanel;
			int preferred = definition.preferredWidth();
			this.preferredWidth = preferred > 0 ? preferred : defaultWidth;
			this.width = this.preferredWidth;
			this.collapsed = definition.collapsible() && definition.startCollapsed();
		}
	}

	/**
	 * Lista ordenada de painéis registrados; a renderização depende desta ordem.
	 */
	private final List<Entry> entries = new ArrayList<>();
	/**
	 * Identificador do painel atualmente ativo (visível), ou {@code null} se nenhum
	 * estiver aberto.
	 */
	private String activeId;

	/**
	 * Registra um novo painel lateral ao final da lista. Não verifica duplicidade
	 * nem reordena; o chamador deve garantir a unicidade do {@code id} e chamar
	 * {@link #sort()} quando necessário.
	 *
	 * @param entry registro do painel a adicionar
	 */
	public void add(Entry entry) {
		entries.add(entry);
	}

	/**
	 * Remove o painel com o identificador informado. Se ele era o painel ativo, o
	 * estado ativo é limpo.
	 *
	 * @param id identificador do painel a remover
	 * @return {@code true} se um painel foi removido, {@code false} caso contrário
	 */
	public boolean remove(String id) {
		Entry entry = find(id);
		if (entry == null) {
			return false;
		}
		entries.remove(entry);
		if (id.equals(activeId)) {
			activeId = null;
		}
		return true;
	}

	/**
	 * Procura um painel pelo identificador.
	 *
	 * @param id identificador procurado (pode ser {@code null})
	 * @return o registro encontrado, ou {@code null} se não existir ou o id for nulo
	 */
	public Entry find(String id) {
		if (id == null) {
			return null;
		}
		for (Entry entry : entries) {
			if (id.equals(entry.id)) {
				return entry;
			}
		}
		return null;
	}

	/**
	 * Retorna o registro do painel ativo.
	 *
	 * @return o registro ativo, ou {@code null} quando nenhum painel está aberto
	 */
	public Entry active() {
		return find(activeId);
	}

	/**
	 * Retorna o identificador do painel ativo.
	 *
	 * @return o id ativo, ou {@code null}
	 */
	public String activeId() {
		return activeId;
	}

	/**
	 * Define o identificador do painel ativo.
	 *
	 * @param id identificador do novo painel ativo, ou {@code null} para limpar
	 */
	public void setActive(String id) {
		this.activeId = id == null ? null : id;
	}

	/**
	 * Retorna a lista mutável de todos os painéis registrados.
	 *
	 * @return a lista interna de registros (não copiada)
	 */
	public List<Entry> entries() {
		return entries;
	}

	/**
	 * Filtra e retorna apenas os painéis configurados no modo
	 * {@link SidePanelMode#DOCKED}, preservando a ordem atual.
	 *
	 * @return nova lista com os painéis ancorados
	 */
	public List<Entry> docked() {
		List<Entry> result = new ArrayList<>();
		for (Entry entry : entries) {
			if (entry.definition.mode() == SidePanelMode.DOCKED) {
				result.add(entry);
			}
		}
		return result;
	}

	/**
	 * Ordena os painéis por {@code definition.order()} e, em caso de empate, pelo
	 * identificador. Essa ordem define a sequência de abas no modo DOCKED.
	 */
	public void sort() {
		entries.sort(Comparator
				.comparingInt((Entry entry) -> entry.definition.order())
				.thenComparing(entry -> entry.id));
	}
}

package com.dsg.ui.componente;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.Icon;

import com.dsg.ui.componente.CustomSideMenu.MenuItem;


/**
 * Modelo de item do menu lateral ({@link CustomSideMenu}) que descreve um
 * nó folha (com ação) ou um grupo com sub-itens.
 *
 * <p>Os itens são criados pelo {@code JPanelApp} a partir de
 * {@link com.dsg.nexusmod.ui.ScreenDefinition}s e de menu contributions de
 * plugins, armazenados em uma lista intermediária e depois convertidos em
 * componentes visuais {@link CustomSideMenu.MenuItem} por
 * {@link CustomSideMenu#addMenuItem(ItemMenu)}.</p>
 *
 * <p>O identificador ({@code id}) é gerado a partir do texto do item no
 * formato {@code com.dsg.ui.componente.CustomSideMenu$MenuItem.<texto>} com
 * espaços substituídos por {@code _}; ele é usado para casar eventos
 * {@code MenuItemBadgeChanged}/{@code MenuItemVisibilityChanged} e para remover
 * itens por padrão de texto. O campo {@code pluginId} registra qual plugin
 * contribuiu o item, permitindo remoção em massa no unload.</p>
 *
 * @see CustomSideMenu
 * @see CustomSideMenu.MenuItem
 */
public class ItemMenu {
	
	private int order;
	private String id;
	private String text;
	private Icon icon;
	private Consumer<CustomSideMenu.MenuItem> action;
	private List<ItemMenu> subItems;
	private Boolean enabled = true;
	private String pluginId;
	
	/**
	 * Cria um item de menu.
	 *
	 * <p>O identificador interno é derivado do texto (espaços trocados por
	 * {@code _}), prefixado com o nome da classe {@link MenuItem}. O estado
	 * inicial é habilitado ({@code enabled = true}) e a ordem padrão é zero.</p>
	 *
	 * @param text texto exibido no menu (não pode ser {@code null}, pois é usado na
	 *        geração do identificador)
	 * @param icon ícone exibido ao lado do texto (pode ser {@code null})
	 * @param consumer ação executada no clique do item (pode ser {@code null} para
	 *        grupos com sub-itens)
	 * @param subItems lista inicial de sub-itens (pode ser {@code null})
	 * @throws NullPointerException se {@code text} for {@code null}
	 */
	public ItemMenu(String text, Icon icon, Consumer<CustomSideMenu.MenuItem> consumer, List<ItemMenu> subItems) {
		super();
		this.text = text;
		this.icon = icon;
		this.action = consumer;
		this.subItems = subItems;
		this.id = String.format("%s.%s", MenuItem.class.getName(), text.trim().replaceAll(" ", "_"));
	}

	/**
	 * Retorna o texto exibido pelo item.
	 *
	 * @return o texto do item
	 */
	public String getText() {
		return text;
	}

	/**
	 * Retorna o ícone associado ao item.
	 *
	 * @return o ícone, ou {@code null} quando não definido
	 */
	public Icon getIcon() {
		return icon;
	}

	/**
	 * Retorna a ação executada ao clicar no item.
	 *
	 * @return o consumidor que recebe o {@link CustomSideMenu.MenuItem} clicado, ou
	 *         {@code null} quando o item é apenas um agrupador
	 */
	public Consumer<CustomSideMenu.MenuItem> getAction() {
		return action;
	}

	/**
	 * Retorna a lista de sub-itens do item.
	 *
	 * @return a lista mutável de sub-itens, ou {@code null} se o item ainda não
	 *         possui sub-itens
	 */
	public List<ItemMenu> getSubItems() {
		return subItems;
	}
	
	/**
	 * Retorna se o item está habilitado.
	 *
	 * @return {@code Boolean.TRUE} habilitado, {@code Boolean.FALSE} desabilitado
	 */
	public Boolean getEnabled() {
		return enabled;
	}

	/**
	 * Define se o item está habilitado.
	 *
	 * @param enabled {@code Boolean.TRUE} para habilitar, {@code Boolean.FALSE}
	 *        para desabilitar
	 */
	public void setEnabled(Boolean enabled) {
		this.enabled = enabled;
	}
	
	/**
	 * Retorna o identificador único do item no menu.
	 *
	 * @return o identificador do item
	 */
	public String getId() {
		return id;
	}

	/**
	 * Substitui o identificador único do item.
	 *
	 * @param id novo identificador
	 */
	public void setId(String id) {
		this.id = id;
	}
	
	/**
	 * Retorna a ordem de exibição do item no menu.
	 *
	 * @return a chave de ordenação (menor vem primeiro)
	 */
	public int getOrder() {
		return order;
	}

	/**
	 * Define a ordem de exibição do item no menu.
	 *
	 * @param order chave de ordenação (menor vem primeiro)
	 */
	public void setOrder(int order) {
		this.order = order;
	}

	/**
	 * Retorna o identificador do plugin que contribuiu o item.
	 *
	 * @return o {@code pluginId}, ou {@code null} para itens internos do host
	 */
	public String getPluginId() {
		return pluginId;
	}

	/**
	 * Define o plugin de origem do item, usado na remoção em massa no unload.
	 *
	 * @param pluginId identificador do plugin de origem
	 */
	public void setPluginId(String pluginId) {
		this.pluginId = pluginId;
	}

	/**
	 * Adiciona um sub-item ao grupo e retorna o próprio item pai (encadeamento).
	 *
	 * @param text texto do sub-item
	 * @param icon ícone do sub-item
	 * @param consumer ação do sub-item
	 * @return este item pai, para encadeamento de chamadas
	 * @see #addSubItemsAndGet(String, Icon, Consumer)
	 */
	public ItemMenu addSubItems(String text, Icon icon, Consumer<CustomSideMenu.MenuItem> consumer) {
		return addSubItemsAndGet(text, icon, consumer);
	}

	/**
	 * Adiciona um sub-item ao grupo e retorna o sub-item recém-criado.
	 *
	 * <p>Se a lista de sub-itens ainda for {@code null}, ela é inicializada. O novo
	 * sub-item é criado com {@link #ItemMenu(String, Icon, Consumer, List)} e
	 * adicionado ao final da lista.</p>
	 *
	 * @param text texto do sub-item
	 * @param icon ícone do sub-item
	 * @param consumer ação executada no clique do sub-item
	 * @return o {@link ItemMenu} criado
	 */
	public ItemMenu addSubItemsAndGet(String text, Icon icon, Consumer<CustomSideMenu.MenuItem> consumer) {
		if(subItems==null) {
			subItems = new ArrayList<ItemMenu>();
		}
		ItemMenu sub = new ItemMenu(text, icon, consumer, null);
		subItems.add(sub);
		return sub;
	}

}

package es.uclm.esibuy.backend.services;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;

import org.springframework.security.access.AccessDeniedException;

import es.uclm.esibuy.backend.dao.ClienteDAO;
import es.uclm.esibuy.backend.dao.ProductoDAO;
import es.uclm.esibuy.backend.dto.FiltroProductosRequest;
import es.uclm.esibuy.backend.dto.ProductoAdministracionResponse;
import es.uclm.esibuy.backend.dto.ProductoCatalogoResponse;
import es.uclm.esibuy.backend.exceptions.DatosNoValidosException;
import es.uclm.esibuy.backend.exceptions.ProductoNoEncontradoException;
import es.uclm.esibuy.backend.model.Cliente;
import es.uclm.esibuy.backend.model.Producto;

// Consultas de solo lectura del catálogo (clientes) y del listado de administración.
public abstract class ConsultaProductos {
    // Listado del administrador: por vendedor y después por nombre, sin distinguir mayúsculas.
    private static final Comparator<Producto> ORDEN_ADMINISTRACION = Comparator
            .comparing(Producto::getVendedor, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
            .thenComparing(Producto::getNombre, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));

    protected final ProductoDAO productoDAO;
    protected final FirmaImagenService firmaImagenes;
    private final ClienteDAO clienteDAO;

    protected ConsultaProductos(ProductoDAO productoDAO, ClienteDAO clienteDAO, FirmaImagenService firmaImagenes) {
        this.productoDAO = productoDAO;
        this.clienteDAO = clienteDAO;
        this.firmaImagenes = firmaImagenes;
    }

    // HU-34: el administrador ve todos los productos (también los desactivados) en solo lectura.
    public List<ProductoAdministracionResponse> consultarProductosParaAdministrador() {
        return productoDAO.findAll().stream()
                .sorted(ORDEN_ADMINISTRACION)
                .map(this::aProductoAdministracionResponse)
                .toList();
    }

    public List<ProductoCatalogoResponse> consultarProductosParaClientes(
            String emailCliente,
            FiltroProductosRequest filtros) {
        boolean clientePremium = esClientePremiumActivo(emailCliente);
        validarFiltros(filtros);

        String nombre = normalizarBusqueda(filtros.nombre() == null ? "" : filtros.nombre().trim());
        return productoDAO.findByEsVisibleTrue().stream()
                .filter(producto -> nombre.isEmpty()
                        || normalizarBusqueda(producto.getNombre()).contains(nombre))
                .filter(producto -> filtros.categoria() == null || filtros.categoria().isBlank()
                        || producto.getCategoria().equalsIgnoreCase(filtros.categoria().trim()))
                .map(producto -> aProductoCatalogoResponse(producto, clientePremium))
                .filter(producto -> filtros.precioMinimo() == null
                        || (producto.precio() != null && producto.precio() >= filtros.precioMinimo()))
                .filter(producto -> filtros.precioMaximo() == null
                        || (producto.precio() != null && producto.precio() <= filtros.precioMaximo()))
                .filter(producto -> filtros.disponible() == null
                        || (Boolean.TRUE.equals(filtros.disponible()) ? producto.stock() > 0 : producto.stock() <= 0))
                .toList();
    }

    public ProductoCatalogoResponse consultarDetalleParaCliente(String emailCliente, String idProducto) {
        boolean clientePremium = esClientePremiumActivo(emailCliente);
        Producto producto = productoDAO.findById(idProducto)
                .filter(Producto::isEsVisible)
                .orElseThrow(ProductoNoEncontradoException::new);

        if (producto.isSoloPremium() && !clientePremium) {
            throw new AccessDeniedException("Este producto solo está disponible para clientes Premium.");
        }

        return aProductoCatalogoResponse(producto, clientePremium);
    }

    // Solo un cliente activo consulta el catálogo. Del cliente solo interesa si es premium.
    private boolean esClientePremiumActivo(String emailCliente) {
        return clienteDAO.findByEmail(emailCliente)
                .filter(cuenta -> cuenta.isActivada() && !cuenta.isBloqueada())
                .map(Cliente::isEsPremium)
                .orElseThrow(() -> new AccessDeniedException(
                        "Solo un cliente activo puede consultar los productos."));
    }

    private static void validarFiltros(FiltroProductosRequest filtros) {
        if (filtros == null) {
            throw new DatosNoValidosException("Los filtros de productos son obligatorios.");
        }
        boolean minimoInvalido = filtros.precioMinimo() != null
                && (!Double.isFinite(filtros.precioMinimo()) || filtros.precioMinimo() < 0);
        boolean maximoInvalido = filtros.precioMaximo() != null
                && (!Double.isFinite(filtros.precioMaximo()) || filtros.precioMaximo() < 0);
        if (minimoInvalido || maximoInvalido) {
            throw new DatosNoValidosException("Los filtros de precio deben ser valores positivos válidos.");
        }
        if (filtros.precioMinimo() != null
                && filtros.precioMaximo() != null
                && filtros.precioMinimo() > filtros.precioMaximo()) {
            throw new DatosNoValidosException("El precio mínimo no puede superar el precio máximo.");
        }
    }

    private ProductoCatalogoResponse aProductoCatalogoResponse(Producto producto, boolean clientePremium) {
        int descuentoAplicado = PrecioProducto.descuentoAplicable(producto, clientePremium);
        return new ProductoCatalogoResponse(
                producto.getId(),
                producto.getNombre(),
                producto.getCategoria(),
                producto.getStock(),
                PrecioProducto.paraCliente(producto, clientePremium),
                producto.getPrecio(),
                producto.getDescuento(),
                producto.getDescuentoPremium(),
                descuentoAplicado,
                !producto.isSoloPremium() || clientePremium ? producto.getDescripcion() : null,
                firmaImagenes.firmar(producto.getImagen()),
                producto.getVendedor(),
                producto.isEsVisible(),
                producto.isSoloPremium(),
                !producto.isSoloPremium() || clientePremium);
    }

    private ProductoAdministracionResponse aProductoAdministracionResponse(Producto producto) {
        return new ProductoAdministracionResponse(
                producto.getId(),
                producto.getNombre(),
                producto.getCategoria(),
                producto.getStock(),
                producto.getDescripcion(),
                producto.getPrecio(),
                producto.getDescuento(),
                producto.getDescuentoPremium(),
                producto.isEsVisible(),
                firmaImagenes.firmar(producto.getImagen()),
                producto.isSoloPremium(),
                producto.getVendedor());
    }

    /*
     * M22: la búsqueda no distingue mayúsculas ni tildes («raton» encuentra «Ratón»).
     * Se compara siempre como texto literal (contains), nunca como expresión regular.
     */
    static String normalizarBusqueda(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(java.util.Locale.ROOT);
    }
}

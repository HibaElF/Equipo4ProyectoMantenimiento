package es.uclm.esibuy.backend.services;

import java.util.List;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import es.uclm.esibuy.backend.dao.CategoriaDAO;
import es.uclm.esibuy.backend.dao.ClienteDAO;
import es.uclm.esibuy.backend.dao.PedidoDAO;
import es.uclm.esibuy.backend.dao.ProductoDAO;
import es.uclm.esibuy.backend.dao.VendedorDAO;
import es.uclm.esibuy.backend.dto.ConsultarProductosResponse;
import es.uclm.esibuy.backend.dto.CrearProductoRequest;
import es.uclm.esibuy.backend.dto.CrearProductoResponse;
import es.uclm.esibuy.backend.dto.ModificarProductoRequest;
import es.uclm.esibuy.backend.exceptions.EstadoProductoException;
import es.uclm.esibuy.backend.exceptions.ProductoNoEncontradoException;
import es.uclm.esibuy.backend.model.Producto;
import es.uclm.esibuy.backend.model.Vendedor;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.validation.Validator;

@Service
public class ProductoService extends ConsultaProductos {
    private final VendedorDAO vendedorDAO;
    private final CategoriaDAO categoriaDAO;
    private final Validator validar;
    private final ProductoImagenService productoImagenService;
    private final PedidoDAO pedidoDAO;
    private final AlertaService alertaService;

    @Autowired
    public ProductoService(
            ProductoDAO productoDAO,
            VendedorDAO vendedorDAO,
            CategoriaDAO categoriaDAO,
            Validator validar,
            ProductoImagenService productoImagenService,
            ClienteDAO clienteDAO,
            PedidoDAO pedidoDAO,
            AlertaService alertaService,
            FirmaImagenService firmaImagenes) {
        super(productoDAO, clienteDAO, firmaImagenes);
        this.vendedorDAO = vendedorDAO;
        this.categoriaDAO = categoriaDAO;
        this.validar = validar;
        this.productoImagenService = productoImagenService;
        this.pedidoDAO = pedidoDAO;
        this.alertaService = alertaService;
    }


    public List<ConsultarProductosResponse> consultarProductosPropios(String emailVendedor) {
        Vendedor vendedor = obtenerVendedorActivo(
                emailVendedor, "Solo un vendedor activo puede consultar sus productos.");

        return productoDAO.findByVendedor(vendedor.getNombreComercial()).stream()
                .map(this::aConsultarProductosResponse)
                .toList();
    }

    private ConsultarProductosResponse aConsultarProductosResponse(Producto producto) {
        return aConsultarProductosResponse(producto, true);
    }

    private ConsultarProductosResponse aConsultarProductosResponse(Producto producto, boolean incluirDescripcion) {
        return new ConsultarProductosResponse(
                producto.getId(),
                producto.getNombre(),
                producto.getCategoria(),
                producto.getStock(),
                incluirDescripcion ? producto.getDescripcion() : null,
                producto.getPrecio(),
                producto.getDescuento(),
                producto.getDescuentoPremium(),
                producto.isEsVisible(),
                firmaImagenes.firmar(producto.getImagen()),
                producto.isSoloPremium());
    }

    public CrearProductoResponse crearProducto(
            String emailVendedor,
            CrearProductoRequest request,
            MultipartFile imagen) {
        Vendedor vendedor = obtenerVendedorActivo(
                emailVendedor, "Solo un vendedor activo puede crear productos.");
        String nombreCategoria = ValidacionProducto.validarDatos(request, validar, categoriaDAO);
        ValidacionProducto.validarStockInicial(request);

        Producto producto = new Producto();
        ValidacionProducto.asignarDatos(producto, request, nombreCategoria);
        producto.setEsVisible(request.esVisible() == null || request.esVisible());
        producto.setSoloPremium(Boolean.TRUE.equals(request.soloPremium()));
        producto.setVendedor(vendedor.getNombreComercial());
        String rutaImagen = productoImagenService.guardar(imagen);
        producto.setImagen(rutaImagen);

        Producto nuevoProducto = EliminacionProducto.guardarLimpiandoImagen(productoImagenService, rutaImagen,
                () -> productoDAO.save(producto));
        alertaService.recomendarNuevoProducto(nuevoProducto);
        return new CrearProductoResponse(
                nuevoProducto.getNombre(),
                nuevoProducto.getCategoria(),
                nuevoProducto.getPrecio(),
                nuevoProducto.getStock(),
                nuevoProducto.getDescuento(),
                nuevoProducto.getDescuentoPremium(),
                firmaImagenes.firmar(nuevoProducto.getImagen()));
    }

    public ConsultarProductosResponse modificarProducto(
            String emailVendedor,
            String idProducto,
            ModificarProductoRequest request,
            MultipartFile imagen) {
        Vendedor vendedor = obtenerVendedorActivo(
                emailVendedor, "Solo un vendedor activo puede modificar sus productos.");
        String nombreCategoria = ValidacionProducto.validarDatos(request, validar, categoriaDAO);
        Producto producto = buscarProductoPropio(vendedor, idProducto);

        int stockActual = producto.getStock();
        int stockNuevo = ValidacionProducto.stockAGuardar(request, stockActual);
        Double precioAnterior = PrecioProducto.paraCliente(producto, false);
        boolean estabaDisponible = AlertaService.estaDisponible(producto);

        // Solo se actualizan los campos permitidos; el vendedor y la visibilidad se conservan.
        ValidacionProducto.asignarDatos(producto, request, nombreCategoria);
        producto.setStock(stockNuevo);
        // La marca «solo premium» es opcional: si no se envía, se conserva la actual.
        if (request.soloPremium() != null) {
            producto.setSoloPremium(request.soloPremium());
        }

        // La imagen es opcional: si no se envía una nueva, se mantiene la actual.
        String imagenAnterior = producto.getImagen();
        String imagenNueva = productoImagenService.guardar(imagen);
        if (imagenNueva != null) {
            producto.setImagen(imagenNueva);
        }

        Producto productoModificado = EliminacionProducto.guardarLimpiandoImagen(productoImagenService,
                imagenNueva, () -> productoDAO.actualizarDatos(producto, stockActual));
        if (imagenNueva != null) {
            productoImagenService.eliminar(imagenAnterior);
        }
        alertaService.avisarSiBajaPrecio(productoModificado, precioAnterior);
        alertaService.avisarSiVuelveADisponible(productoModificado, estabaDisponible);
        return aConsultarProductosResponse(productoModificado);
    }

    private Vendedor obtenerVendedorActivo(String emailVendedor, String mensajeAccesoDenegado) {
        return vendedorDAO.findByEmail(emailVendedor)
                .filter(cuenta -> cuenta.isActivada() && !cuenta.isBloqueada())
                .orElseThrow(() -> new AccessDeniedException(mensajeAccesoDenegado));
    }

    // Un producto ajeno se trata como inexistente para no revelar productos de otros vendedores.
    private Producto buscarProductoPropio(Vendedor vendedor, String idProducto) {
        return productoDAO.findById(idProducto)
                .filter(encontrado -> vendedor.getNombreComercial().equals(encontrado.getVendedor()))
                .orElseThrow(ProductoNoEncontradoException::new);
    }

    public void activarProducto(String emailVendedor, String idProducto) {
        cambiarEstadoProducto(emailVendedor, idProducto, true);
    }

    public void desactivarProducto(String emailVendedor, String idProducto) {
        cambiarEstadoProducto(emailVendedor, idProducto, false);
    }

    private void cambiarEstadoProducto(String emailVendedor, String idProducto, boolean activo) {
        Vendedor vendedor = obtenerVendedorActivo(
                emailVendedor, "Solo un vendedor activo puede cambiar el estado de sus productos.");
        Producto producto = buscarProductoPropio(vendedor, idProducto);

        if (producto.isEsVisible() == activo) {
            throw new EstadoProductoException(activo);
        }

        // La desactivación es lógica: solo cambia el estado, el producto nunca se elimina.
        boolean estabaDisponible = AlertaService.estaDisponible(producto);
        producto.setEsVisible(activo);
        productoDAO.actualizarVisibilidad(producto.getId(), activo);
        alertaService.avisarSiVuelveADisponible(producto, estabaDisponible);
    }

    public void eliminarProducto(String emailVendedor, String idProducto) {
        Vendedor vendedor = obtenerVendedorActivo(
                emailVendedor, "Solo un vendedor activo puede eliminar sus productos.");
        Producto producto = productoDAO.findById(idProducto)
                .orElseThrow(ProductoNoEncontradoException::new);
        EliminacionProducto.comprobarEliminable(vendedor, producto, pedidoDAO);

        productoDAO.delete(producto);
        EliminacionProducto.eliminarImagen(productoImagenService, producto.getImagen());
    }
}
